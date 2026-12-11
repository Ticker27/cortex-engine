package com.cortex.engine.core.activity

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.util.Log
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import com.cortex.engine.core.ClientConfig

/**
 * `IPackageManager` proxy for the guest package.
 *
 * A game asks the framework about **itself** (`getPackageInfo(getPackageName())`,
 * `getApplicationInfo`, `resolveActivity`, `checkPermission`). Inside a virtual
 * process those calls name a package the host's PackageManager has never heard
 * of, so they fail with `NameNotFoundException` and the game treats it as a
 * broken install.
 *
 * The proxy answers for the guest package from the cached `PackageInfo` and
 * forwards every other call — and every other package name — to the platform.
 */
object PackageManagerProxy {

    private const val TAG = "Cortex.PMS"

    @Volatile
    private var installed = false

    private var guestInfo: PackageInfo? = null

    fun install(config: ClientConfig, packageInfo: PackageInfo?) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            guestInfo = packageInfo
            runCatching {
                val threadClass = Class.forName("android.app.ActivityThread")
                val thread = threadClass.getDeclaredMethod("currentActivityThread")
                    .apply { isAccessible = true }
                    .invoke(null) ?: return@runCatching

                val field = threadClass.getDeclaredField("sPackageManager")
                    .apply { isAccessible = true }
                val base = field.get(thread) ?: return@runCatching

                val iface = Class.forName("android.content.pm.IPackageManager")
                val proxy = Proxy.newProxyInstance(
                    iface.classLoader,
                    arrayOf(iface),
                    Handler(base, config),
                )
                field.set(thread, proxy)
                installed = true
                Log.i(TAG, "IPackageManager proxy installed for ${config.packageName}")
            }.onFailure { Log.w(TAG, "cannot install proxy", it) }
        }
    }

    internal fun reset() {
        installed = false
        guestInfo = null
    }

    private class Handler(
        private val base: Any,
        private val config: ClientConfig,
    ) : InvocationHandler {

        override fun invoke(proxy: Any?, method: Method, args: Array<out Any?>?): Any? {
            val name = method.name
            val first = args?.firstOrNull() as? String

            val answersGuest = first == config.packageName
            if (answersGuest) {
                when (name) {
                    "getPackageInfo", "getPackageInfoAsUser" -> return guestPackageInfo()
                    "getApplicationInfo", "getApplicationInfoAsUser" -> return guestAppInfo()
                    "getActivityInfo" -> return guestActivityInfo(args)
                    "resolveIntent", "resolveActivity" -> {
                        val intent = args?.getOrNull(0) as? android.content.Intent
                        return intent?.let { com.cortex.engine.core.va.VPackageManagerService.resolve(it) }
                    }
                    "queryIntentActivities" -> {
                        val intent = args?.getOrNull(0) as? android.content.Intent
                        return intent?.let { com.cortex.engine.core.va.VPackageManagerService.queryActivities(it) }
                            ?: emptyList<android.content.pm.ResolveInfo>()
                    }
                    "checkPermission" -> return android.content.pm.PackageManager.PERMISSION_GRANTED
                    "getPackagesForUid" -> return arrayOf(config.packageName)
                }
            }
            return try {
                method.invoke(base, *(args ?: emptyArray()))
            } catch (t: java.lang.reflect.InvocationTargetException) {
                throw t.targetException
            }
        }

        private fun guestPackageInfo(): PackageInfo =
            com.cortex.engine.core.va.VPackageManagerService.packageInfo() ?: guestInfo ?: PackageInfo().apply {
            packageName = config.packageName
            versionName = "0"
            applicationInfo = guestAppInfo()
        }

        private fun guestAppInfo(): ApplicationInfo =
            GuestAppInfo.current() ?: ApplicationInfo().apply {
                packageName = config.packageName
                sourceDir = config.sourceDir
                publicSourceDir = config.sourceDir
                nativeLibraryDir = config.nativeLibDir
                dataDir = config.dataDir
            }

        private fun guestActivityInfo(args: Array<out Any?>?): Any? {
            val info = guestInfo ?: return null
            val className = args?.getOrNull(1) as? String ?: return info.activities?.firstOrNull()
            return info.activities?.firstOrNull { it.name == className }
        }
    }
}
