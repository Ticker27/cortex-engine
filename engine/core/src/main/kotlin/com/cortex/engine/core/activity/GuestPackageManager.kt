package com.cortex.engine.core.activity

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.os.Process
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.apps.InstalledApp
import com.cortex.engine.core.apps.PackageRepository
import java.lang.reflect.Field
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * Guest-visible PackageManager (B5b).
 *
 * A guest's `getPackageManager()` must answer from the engine's package index
 * — the guest APK is not installed on the device, so the real PackageManager
 * knows nothing about it. Rather than reimplement the (huge) public API, the
 * engine swaps the real `PackageManager`'s hidden `IPackageManager` binder
 * field for a dynamic proxy: identity queries (package/application/activity
 * info, installed lists, launch intents, permission checks) are answered from
 * [PackageRepository]; everything else is forwarded to the original binder so
 * the stub's own framework calls keep working.
 *
 * The swap is one per process (a slot process hosts exactly one guest), and
 * every branch logs: a silent failure here means the guest sees the host's
 * packages instead of its own.
 */
object GuestPackageManager {

    private const val TAG = "Cortex.GuestPM"

    /** Field candidates: `mPM` on every AOSP release this targets. */
    private val PM_FIELDS = listOf("mPM", "mPackageManager")

    private val lock = Any()
    @Volatile
    private var installed = false
    private var realPm: Any? = null
    private var hostIcon: Drawable? = null
    private val proxies = ConcurrentHashMap<String, Any>()

    /**
     * Swaps the process PackageManager's binder field. Idempotent; returns
     * false (with a log) when the field cannot be reached on this release.
     */
    fun install(context: Context, packageName: String): Boolean {
        synchronized(lock) {
            if (installed) return true

            val pm = context.packageManager
            val field = PM_FIELDS.mapNotNull { name ->
                runCatching { pm.javaClass.getDeclaredField(name) }.getOrNull()
            }.firstOrNull() ?: run {
                EngineLog.e(TAG, "no IPackageManager field (${PM_FIELDS.joinToString()}) on this release")
                return false
            }
            field.isAccessible = true
            // `mPM` is final. ART permits the write, but drop the flag first so
            // no release can turn it into an IllegalAccessException.
            clearFinalFlag(field)
            val real = field.get(pm) ?: run {
                EngineLog.e(TAG, "IPackageManager field ${field.name} is null")
                return false
            }

            // Captured before the swap: the host icon is the fallback for every
            // guest package (the sandbox does not ship per-app icons).
            hostIcon = runCatching { pm.getApplicationIcon(context.packageName) }
                .onFailure { EngineLog.w(TAG, "host icon unavailable", it) }
                .getOrNull()

            val proxy = proxyFor(packageName, real)
            field.set(pm, proxy)
            swapStaticCache(proxy)
            realPm = real
            installed = true
            EngineLog.i(TAG, "swapped ${field.name} for guest index (package=$packageName)")
            return true
        }
    }

    /**
     * Base-class `PackageManager` methods reach the binder through the static
     * `ActivityThread.getPackageManager()` cache, not the instance field — so
     * the cache is swapped too, or `getPackageArchiveInfo` and friends would
     * bypass the guest index entirely.
     */
    private fun swapStaticCache(proxy: Any) {
        runCatching {
            val activityThread = Class.forName("android.app.ActivityThread")
            val cache = activityThread.getDeclaredField("sPackageManager")
            cache.isAccessible = true
            clearFinalFlag(cache)
            cache.set(null, proxy)
            EngineLog.i(TAG, "swapped ActivityThread.sPackageManager for guest index")
        }.onFailure { EngineLog.w(TAG, "static PM cache swap skipped: ${it.javaClass.simpleName}") }
    }

    /**
     * The PackageManager a guest context should hand out: the real instance,
     * with its binder field swapped. Ensures the swap has happened.
     */
    fun forPackage(context: Context, packageName: String): PackageManager {
        install(context, packageName)
        return context.packageManager
    }

    /**
     * Drops the FINAL flag on [field] through the reflective `Field.modifiers`
     * field of `java.lang.reflect.Field` itself: the SDK stub exposes
     * `Field.modifiers` as read-only, so a direct assignment does not compile.
     * ART permits writing a final field with `isAccessible` set either way;
     * this only keeps a future release from turning the write into an
     * IllegalAccessException.
     */
    private fun clearFinalFlag(field: Field) {
        runCatching {
            val modifiers = Field::class.java.getDeclaredField("modifiers")
            modifiers.isAccessible = true
            modifiers.setInt(field, field.modifiers and java.lang.reflect.Modifier.FINAL.inv())
        }.onFailure { EngineLog.w(TAG, "cannot clear final flag on ${field.name}: ${it.javaClass.simpleName}") }
    }

    private fun proxyFor(packageName: String, real: Any): Any =
        proxies.getOrPut(packageName) {
            val ipm = Class.forName("android.content.pm.IPackageManager")
            Proxy.newProxyInstance(
                ipm.classLoader,
                arrayOf(ipm),
                GuestPmHandler(real),
            )
        }

    /** Answers guest queries from the index, delegates the rest to the real binder. */
    private class GuestPmHandler(private val real: Any) : InvocationHandler {

        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>): Any? {
            val name = method.name
            val a = args.orEmpty()

            return when (name) {
                // --- identity: answered from the engine index ------------------
                "getPackageInfo", "getPackageInfoAsUser" -> packageInfo(a)
                "getApplicationInfo", "getApplicationInfoAsUser" -> applicationInfo(a)
                "getActivityInfo" -> activityInfo(a)
                "getInstalledPackages" -> installedPackages(a)
                "getInstalledApplications" -> installedApplications(a)
                "getLaunchIntentForPackage" -> launchIntent(a)
                "queryIntentActivities" -> queryIntentActivities(a)
                "resolveActivity" -> resolveActivity(a)
                "checkPermission" -> PackageManager.PERMISSION_GRANTED
                "getPackagesForUid" -> packagesForUid(a)
                "getPackageArchiveInfo" -> packageArchiveInfo(a)
                "getApplicationIcon", "getPackageIcon" -> hostIcon
                "getApplicationLabel" -> applicationLabel(a)
                // --- everything else: the real binder ---------------------------
                else -> delegate(method, a)
            }
        }

        private fun delegate(method: Method, args: Array<out Any?>): Any? =
            try {
                method.invoke(real, *args)
            } catch (e: InvocationTargetException) {
                // Rethrow the binder's own exception (RemoteException etc.) so
                // PackageManager's declared signatures stay honest.
                throw e.targetException
            }

        private fun find(packageName: String?): InstalledApp? =
            packageName?.let { PackageRepository.find(it) }

        private fun packageInfo(args: Array<out Any?>): PackageInfo? {
            val app = find(args.firstOrNull() as? String) ?: return null
            val flags = (args.getOrNull(1) as? Int) ?: 0
            return PackageInfo().apply {
                packageName = app.packageName
                versionCode = app.versionCode.toInt()
                versionName = app.versionName
                applicationInfo = applicationInfoFor(app)
                if (flags and PackageManager.GET_ACTIVITIES != 0) {
                    activities = app.activities.map { activityName ->
                        android.content.pm.ActivityInfo().apply {
                            name = activityName
                            exported = true
                            applicationInfo = applicationInfoFor(app)
                        }
                    }.toTypedArray()
                }
            }
        }

        private fun applicationInfo(args: Array<out Any?>): ApplicationInfo? =
            find(args.firstOrNull() as? String)?.let { applicationInfoFor(it) }

        private fun activityInfo(args: Array<out Any?>): android.content.pm.ActivityInfo? {
            val component = args.firstOrNull() as? android.content.ComponentName ?: return null
            val app = find(component.packageName) ?: return null
            val activityName = component.className ?: return null
            if (app.activities.none { it == activityName }) return null
            return android.content.pm.ActivityInfo().apply {
                name = activityName
                exported = true
                applicationInfo = applicationInfoFor(app)
            }
        }

        private fun installedPackages(args: Array<out Any?>): Any {
            val flags = (args.firstOrNull() as? Int) ?: 0
            val items = PackageRepository.all().map { app ->
                PackageInfo().apply {
                    packageName = app.packageName
                    versionCode = app.versionCode.toInt()
                    versionName = app.versionName
                    applicationInfo = applicationInfoFor(app)
                    if (flags and PackageManager.GET_ACTIVITIES != 0) {
                        activities = app.activities.map { activityName ->
                            android.content.pm.ActivityInfo().apply {
                                name = activityName
                                exported = true
                                applicationInfo = applicationInfoFor(app)
                            }
                        }.toTypedArray()
                    }
                }
            }
            return slice(items)
        }

        private fun installedApplications(args: Array<out Any?>): Any =
            slice(PackageRepository.all().map { applicationInfoFor(it) })

        /**
         * The AIDL list methods return `ParceledListSlice` — the caller
         * (ApplicationPackageManager) calls `getList()` on the result, so a
         * plain List would blow up with a ClassCastException. The class is
         * reflected for the same reason as IPackageManager.
         */
        private fun <T> slice(items: List<T>): Any {
            val type = Class.forName("android.content.pm.ParceledListSlice")
            return type.getConstructor(List::class.java).newInstance(items)
        }

        private fun launchIntent(args: Array<out Any?>): Intent? {
            val app = find(args.firstOrNull() as? String) ?: return null
            val launch = app.launchActivity ?: return null
            return Intent().apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                setComponent(android.content.ComponentName(app.packageName, launch))
            }
        }

        private fun queryIntentActivities(args: Array<out Any?>): Any {
            val intent = args.firstOrNull() as? Intent ?: return slice(emptyList<ResolveInfo>())
            // The sandbox only resolves MAIN/LAUNCHER: that is what a launcher
            // asks for, and it keeps ambiguous queries from leaking the index.
            if (intent.action != Intent.ACTION_MAIN) return slice(emptyList<ResolveInfo>())
            return slice(PackageRepository.all().mapNotNull { app ->
                app.launchActivity?.let { launch ->
                    ResolveInfo().apply {
                        activityInfo = android.content.pm.ActivityInfo().apply {
                            name = launch
                            exported = true
                            applicationInfo = applicationInfoFor(app)
                        }
                        resolvePackageName = app.packageName
                    }
                }
            })
        }

        private fun resolveActivity(args: Array<out Any?>): ResolveInfo? {
            val intent = args.firstOrNull() as? Intent ?: return null
            val component = intent.component ?: return null
            val app = find(component.packageName) ?: return null
            if (app.activities.none { it == component.className }) return null
            return ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply {
                    name = component.className ?: ""
                    exported = true
                    applicationInfo = applicationInfoFor(app)
                }
                resolvePackageName = app.packageName
            }
        }

        private fun packagesForUid(args: Array<out Any?>): Array<String> {
            val uid = (args.firstOrNull() as? Int) ?: return emptyArray()
            val all = PackageRepository.all()
            // The slot process runs with the host's real uid; from the guest's
            // point of view that uid is its own virtual identity, so it sees
            // the whole virtual device. Explicit virtual uids map to userId.
            val matches = if (uid == Process.myUid()) all else all.filter { it.userId == uid }
            return matches.map { it.packageName }.toTypedArray()
        }

        private fun packageArchiveInfo(args: Array<out Any?>): PackageInfo? {
            val apkPath = args.firstOrNull() as? String ?: return null
            // The guest sees the virtual path; the engine index holds the real
            // one — accept either.
            val app = PackageRepository.all().firstOrNull {
                it.apkPath == apkPath || it.guestApkPath == apkPath
            } ?: return null
            return packageInfo(arrayOf<Any>(app.packageName, args.getOrNull(1) as? Int ?: 0))
        }

        private fun applicationLabel(args: Array<out Any?>): CharSequence {
            val info = args.firstOrNull() as? ApplicationInfo ?: return ""
            return find(info.packageName)?.label ?: info.packageName ?: ""
        }

        private fun applicationInfoFor(app: InstalledApp): ApplicationInfo =
            ApplicationInfo().apply {
                packageName = app.packageName
                name = app.applicationClass
                sourceDir = app.guestApkPath
                publicSourceDir = app.guestApkPath
                dataDir = app.guestDataDir
            }
    }
}
