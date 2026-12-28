package com.cortex.engine.core.activity

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.apps.PackageRepository
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * A `PackageManager` proxy that answers guest-visible queries from the engine
 * index and forwards everything else to the real binder.
 *
 * This is the Java-layer spoofing core of the guest mechanism. The guest process
 * asks the system for its own package info; the real `PackageManagerService`
 * would reject the request because the guest's package name does not match any
 * installed package on the host. The proxy intercepts those calls and answers
 * from [PackageRepository] (the engine's own index of frozen guest APKs),
 * spoofing the package name/UID to match what the guest expects.
 *
 * Methods the guest relies on are intercepted; everything else is delegated
 * to the real binder (the underlying `IPackageManager`), so a guest that
 * reaches into an unimplemented method still gets real-system behavior rather
 * than a crash.
 */
class GuestPackageManager(
    real: PackageManager,
    private val config: ClientConfig,
) {

    private val tag = "Cortex.GuestPM"

    /**
     * The wrapped binder. On API 30+ the `PackageManager` object is a wrapper
     * around an `IPackageManager` binder; we extract the binder and wrap it in
     * a dynamic proxy so every call is intercepted.
     */
    private val proxy: PackageManager = createProxy(real)

    fun delegate(): PackageManager = proxy

    private fun createProxy(real: PackageManager): PackageManager {
        // Extract the IPackageManager binder from the real PackageManager.
        // The binder is stored in a field named "mPM" (API < 30) or accessed
        // via the PackageManager's internal holder.
        val binder = extractBinder(real) ?: run {
            EngineLog.e(tag, "failed to extract IPackageManager binder; using real PM unwrapped")
            return real
        }

        return Proxy.newProxyInstance(
            binder.classLoader,
            arrayOf(android.content.pm.IPackageManager::class.java),
            GuestPmHandler(binder, config),
        ) as PackageManager
    }

    private fun extractBinder(real: PackageManager): Any? {
        // PackageManager holds the IPackageManager binder in a field. The field
        // name changed across versions; we try the known names.
        for (fieldName in listOf("mPM", "mPackageManager")) {
            runCatching {
                val field = real.javaClass.getDeclaredField(fieldName)
                field.isAccessible = true
                return field.get(real)
            }
        }
        // API 30+: the binder is wrapped in a PackageManager$ApplicationPackageManager.
        // Try the parent class hierarchy.
        var cls: Class<*>? = real.javaClass
        while (cls != null && cls != Any::class.java) {
            for (field in cls.declaredFields) {
                if (field.type.name.contains("IPackageManager")) {
                    field.isAccessible = true
                    return field.get(real)
                }
            }
            cls = cls.superclass
        }
        return null
    }

    /**
     * InvocationHandler that spoofs package-related calls and delegates the
     * rest to the real `IPackageManager` binder.
     */
    private class GuestPmHandler(
        private val target: Any,
        private val config: ClientConfig,
    ) : InvocationHandler {

        override fun invoke(proxy: Any, method: Method, args: Array<out Any>?): Any? {
            val methodName = method.name

            // ---- intercepted: answered from the engine index ----------------

            if (methodName == "getPackageInfo") {
                return handleGetPackageInfo(args)
            }
            if (methodName == "getApplicationInfo") {
                return handleGetApplicationInfo(args)
            }
            if (methodName == "getActivityInfo") {
                return handleGetActivityInfo(args)
            }
            if (methodName == "checkPermission") {
                // Every permission check returns GRANTED: the guest runs inside
                // the sandbox, so it should not be denied by a host-level check.
                return android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            if (methodName == "getPackagesForUid") {
                return handleGetPackagesForUid(args)
            }
            if (methodName == "getInstalledPackages") {
                return handleGetInstalledPackages(args)
            }
            if (methodName == "getInstalledApplications") {
                return handleGetInstalledApplications(args)
            }
            if (methodName == "getLaunchIntentForPackage") {
                return handleGetLaunchIntent(args)
            }
            if (methodName == "queryIntentActivities") {
                return handleQueryIntentActivities(args)
            }
            if (methodName == "resolveActivity") {
                return handleResolveActivity(args)
            }
            if (methodName == "getPackageArchiveInfo") {
                return handleGetPackageArchiveInfo(args)
            }
            if (methodName == "getApplicationIcon") {
                return handleGetApplicationIcon(args)
            }
            if (methodName == "getApplicationLabel") {
                return handleGetApplicationLabel(args)
            }

            // ---- delegated: forward to the real binder ----------------------

            return delegate(method, args)
        }

        // ---- intercepted handlers ------------------------------------------

        private fun handleGetPackageInfo(args: Array<out Any>?): Any? {
            val pkg = (args?.getOrNull(0) as? String) ?: return null
            if (pkg != config.packageName) return null
            return PackageRepository.getPackageInfo(pkg)
        }

        private fun handleGetApplicationInfo(args: Array<out Any>?): Any? {
            val pkg = (args?.getOrNull(0) as? String) ?: return null
            if (pkg != config.packageName) return null
            return PackageRepository.getApplicationInfo(pkg)
        }

        private fun handleGetActivityInfo(args: Array<out Any>?): Any? {
            val intent = args?.getOrNull(0) as? android.content.Intent ?: return null
            val pkg = intent.component?.packageName ?: return null
            if (pkg != config.packageName) return null
            // Synthesize an ActivityInfo from the guest APK's manifest.
            return PackageRepository.getActivityInfo(pkg, intent.component?.className)
        }

        private fun handleGetPackagesForUid(args: Array<out Any>?): Array<String> {
            val uid = (args?.getOrNull(0) as? Int) ?: return emptyArray()
            // The guest's UID maps to itself in the spoofed view.
            if (uid == config.appId) return arrayOf(config.packageName)
            return emptyArray()
        }

        private fun handleGetInstalledPackages(args: Array<out Any>?): List<android.content.pm.PackageInfo> {
            return PackageRepository.getInstalledPackages()
        }

        private fun handleGetInstalledApplications(args: Array<out Any>?): List<ApplicationInfo> {
            return PackageRepository.getInstalledApplications()
        }

        private fun handleGetLaunchIntent(args: Array<out Any>?): android.content.Intent? {
            val pkg = (args?.getOrNull(0) as? String) ?: return null
            if (pkg != config.packageName) return null
            // The launch intent targets the stub ProxyActivity in this slot's process.
            return android.content.Intent(config.packageName, null).apply {
                component = android.content.ComponentName(
                    config.packageName,
                    "com.cortex.engine.stub.ProxyActivity\$P${config.slotId}",
                )
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        private fun handleQueryIntentActivities(args: Array<out Any>?): List<android.content.pm.ResolveInfo> {
            return PackageRepository.queryIntentActivities(args?.getOrNull(0) as? android.content.Intent)
        }

        private fun handleResolveActivity(args: Array<out Any>?): android.content.pm.ResolveInfo? {
            return PackageRepository.resolveActivity(args?.getOrNull(0) as? android.content.Intent)
        }

        private fun handleGetPackageArchiveInfo(args: Array<out Any>?): android.content.pm.PackageInfo? {
            val apkPath = (args?.getOrNull(0) as? String) ?: return null
            if (!apkPath.endsWith(".apk")) return null
            return PackageRepository.getPackageArchiveInfo(apkPath)
        }

        private fun handleGetApplicationIcon(args: Array<out Any>?): android.graphics.drawable.Drawable? {
            val pkg = (args?.getOrNull(0) as? String) ?: return null
            // Return the host's icon for the guest; we do not extract icons
            // from the frozen APK (that is a rendering concern, not a spoofing
            // concern).
            return null
        }

        private fun handleGetApplicationLabel(args: Array<out Any>?): CharSequence? {
            val pkg = (args?.getOrNull(0) as? String) ?: return null
            return PackageRepository.getApplicationLabel(pkg)
        }

        // ---- delegation ----------------------------------------------------

        private fun delegate(method: Method, args: Array<out Any>?): Any? {
            try {
                return method.invoke(target, *(args ?: emptyArray()))
            } catch (e: java.lang.reflect.InvocationTargetException) {
                // Rethrow the target exception so the caller sees the real
                // exception type, not an InvocationTargetException wrapper.
                throw e.targetException
            }
        }
    }

    companion object {
        /**
         * Wrap a [Context]'s PackageManager in a [GuestPackageManager] and
         * return the proxy that should be used everywhere.
         */
        fun wrap(context: Context, config: ClientConfig): PackageManager =
            GuestPackageManager(context.packageManager, config).delegate()
    }
}
