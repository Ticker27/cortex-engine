package com.cortex.engine.core

import com.cortex.engine.api.EngineContract
import com.cortex.engine.api.EngineRole
import com.cortex.engine.core.activity.ActivityThreadPatcher
import com.cortex.engine.core.apps.PackageConf
import com.cortex.engine.core.va.VPackageManagerService
import com.cortex.engine.core.activity.GuestAppInfo
import com.cortex.engine.core.activity.GuestApplication
import com.cortex.engine.core.activity.GuestNativeLibs
import com.cortex.engine.core.activity.GuestProviders
import com.cortex.engine.core.activity.PackageManagerProxy
import com.cortex.engine.core.storage.RootLayout

/**
 * Client-side half of the attach handshake.
 *
 * A guest process is not considered attached until its process/slot identity,
 * native policy hooks, and ActivityThread instrumentation have all succeeded.
 */
object ClientBootstrap {

    private const val TAG = "Cortex.ClientBootstrap"

    @Volatile
    var attached: Boolean = false
        private set

    @Volatile
    private var attachedConfig: ClientConfig? = null

    /** Called from Application.attachBaseContext in a CLIENT process. */
    fun awaitAttach() {
        EngineLog.i(TAG, "process ${Engine.processName} waiting for attach")
    }

    /** Returns RESULT_OK only when the complete attach path is ready. */
    fun attach(config: ClientConfig): Int {
        if (!config.isValid()) return EngineContract.RESULT_BAD_REQUEST
        if (Engine.role != EngineRole.CLIENT ||
            config.slotId !in 0 until Engine.SLOT_COUNT ||
            config.processName != Engine.processName ||
            Engine.processName != "${Engine.context.packageName}:p${config.slotId}"
        ) {
            EngineLog.e(TAG, "attach identity mismatch: process=${Engine.processName} config=$config")
            return EngineContract.RESULT_ATTACH_REJECTED
        }

        synchronized(this) {
            if (attached) {
                if (sameConfig(attachedConfig, config)) return EngineContract.RESULT_OK
                // Reference behaviour: `_Engine_|_init_process_` simply adopts the
                // new client config (P2(cfg)). A slot therefore serves one guest
                // at a time and can be handed to another app without a process
                // restart; the previous guest's rules are dropped first.
                return reattach(config)
            }

            if (!Native.init(android.os.Build.VERSION.SDK_INT)) {
                EngineLog.e(TAG, "native library unavailable; refusing guest attach")
                return EngineContract.RESULT_NATIVE_UNAVAILABLE
            }

            return try {
                val expectedRules = installGuestPathRules(config)
                if (Engine.io.size() != expectedRules) {
                    EngineLog.e(TAG, "incomplete IO rule set: ${Engine.io.size()}/$expectedRules")
                    return rejectAttach(EngineContract.RESULT_HOOKS_UNAVAILABLE)
                }
                if (!Native.installHooks()) {
                    EngineLog.e(TAG, "required native hooks incomplete; refusing guest attach")
                    return rejectAttach(EngineContract.RESULT_HOOKS_UNAVAILABLE)
                }
                if (!ActivityThreadPatcher.install()) {
                    EngineLog.e(TAG, "ActivityThread instrumentation unavailable; refusing guest attach")
                    return rejectAttach(EngineContract.RESULT_INSTRUMENTATION_UNAVAILABLE)
                }

                publishProcIdentity(config)
                // VA core: the guest must see its own ApplicationInfo, otherwise
                // nativeLibraryDir resolves to the host and loadLibrary fails.
                GuestAppInfo.install(config)
                VPackageManagerService.install(Engine.context, config)
                // Guest libraries are resolved through the class loader's library
                // path (ApplicationInfo.nativeLibraryDir), exactly as the platform
                // does. Preloading them into the host's linker namespace would
                // collide with the engine's own libc++/STL sonames.
                // Native must be mapped before providers: a provider's onCreate
                // calls JNI methods that only exist once their lib is loaded.
                GuestNativeLibs.preload(config)
                GuestApplication.prepare(Engine.context, config)

                // VA core: the platform runs providers before Application.onCreate
                // and that is where Unity/analytics libs are mapped; and the guest
                // must be able to query the framework about itself.
                val guestPackage = PackageConf.read(Engine.context, config.packageName)
                GuestProviders.start(Engine.context, config, guestPackage?.providers.orEmpty())
                GuestApplication.start()
                PackageManagerProxy.install(
                    config,
                    runCatching {
                        Engine.context.packageManager.getPackageArchiveInfo(config.sourceDir, 0)
                    }.getOrNull(),
                )

                Engine.clientConfig = config
                attachedConfig = config
                attached = true
                EngineLog.i(TAG, "attached: $config (ioRules=${Engine.io.size()}, hooks=complete)")
                EngineContract.RESULT_OK
            } catch (t: Throwable) {
                EngineLog.e(TAG, "attach failed for ${config.packageName}", t)
                rejectAttach(EngineContract.RESULT_ATTACH_REJECTED)
            }
        }
    }

    /**
     * Hands an already-attached slot to a different guest.
     *
     * Hooks and the instrumentation wrapper are process-wide and stay in place;
     * only the tenant-scoped path rules and the identity change.
     */
    private fun reattach(config: ClientConfig): Int {
        return try {
            val previous = attachedConfig?.packageName
            Engine.io.clear()
            installGuestPathRules(config)
            val expected = installGuestPathRules(config)
            if (Engine.io.size() != expected) {
                EngineLog.e(TAG, "reattach produced ${Engine.io.size()}/$expected rules")
                return EngineContract.RESULT_HOOKS_UNAVAILABLE
            }
            publishProcIdentity(config)
            Engine.clientConfig = config
            attachedConfig = config
            EngineLog.i(TAG, "reattached slot ${config.slotId}: $previous -> ${config.packageName}")
            EngineContract.RESULT_OK
        } catch (t: Throwable) {
            EngineLog.e(TAG, "reattach failed for ${config.packageName}", t)
            EngineContract.RESULT_ATTACH_REJECTED
        }
    }

    /**
     * The reference engine exposes a per-slot `/proc/<pid>/cmdline` that reports
     * the **guest** package, so guest code reading its own proc entry does not
     * see the host. The same file is written here for the slot process.
     */
    private fun publishProcIdentity(config: ClientConfig) {
        runCatching {
            val dir = RootLayout.procDir(Engine.context, android.os.Process.myPid())
            java.io.File(dir, "cmdline").writeText(config.packageName + "\u0000")
        }.onFailure { EngineLog.w(TAG, "cannot publish proc identity", it) }
    }

    /**
     * A rejected attach must not leave tenant rules or a partially installed
     * instrumentation wrapper behind. Native hooks may remain patched, but
     * with an empty policy table they cannot redirect paths for a rejected guest.
     */
    private fun rejectAttach(result: Int): Int {
        runCatching { Engine.io.clear() }
            .onFailure { EngineLog.e(TAG, "failed to clear rules after rejected attach", it) }
        runCatching { ActivityThreadPatcher.restore() }
            .onFailure { EngineLog.e(TAG, "failed to restore instrumentation after rejected attach", it) }
        return result
    }

    private fun sameConfig(left: ClientConfig?, right: ClientConfig): Boolean {
        if (left == null) return false
        return left.packageName == right.packageName &&
            left.processName == right.processName &&
            left.slotId == right.slotId &&
            left.userId == right.userId &&
            left.appId == right.appId &&
            left.flags == right.flags &&
            left.dataDir == right.dataDir &&
            left.sourceDir == right.sourceDir &&
            left.nativeLibDir == right.nativeLibDir &&
            left.guestApkPath == right.guestApkPath &&
            left.guestDataDir == right.guestDataDir &&
            left.contractVersion == right.contractVersion
    }

    /** Guest-visible paths → engine paths for this process's single guest. */
    private fun installGuestPathRules(config: ClientConfig): Int {
        val appDir = com.cortex.engine.core.storage.RootLayout.appDir(
            Engine.context, config.packageName
        )
        val userData = java.io.File(config.dataDir)
        val userDe = com.cortex.engine.core.storage.RootLayout.userDe(
            Engine.context, config.packageName, config.userId
        )
        val external = com.cortex.engine.core.storage.RootLayout.externalData(
            Engine.context, config.packageName, config.userId
        )

        Engine.io.addRule(config.guestDataDir, userData.absolutePath)
        Engine.io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestDataLegacy(config.packageName),
            userData.absolutePath
        )
        Engine.io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestDataDe(config.packageName, config.userId),
            userDe.absolutePath
        )
        Engine.io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestExternal(config.packageName, config.userId),
            external.absolutePath
        )
        Engine.io.addRule(
            com.cortex.engine.core.storage.RootLayout.guestAppDir(config.packageName),
            appDir.absolutePath
        )
        // `data/app/<pkg>/base.apk` is not materialised: map the file itself to
        // the real installed APK, which is what the reference serves.
        if (config.sourceDir.isNotEmpty()) {
            Engine.io.addRule(
                com.cortex.engine.core.storage.RootLayout.guestApk(config.packageName),
                config.sourceDir
            )
        }
        val expected = if (config.sourceDir.isNotEmpty()) 6 else 5
        EngineLog.i(TAG, "rules installed: ${Engine.io.size()}/$expected (guest=${config.packageName})")
        return expected
    }

    internal fun reset() {
        attached = false
        attachedConfig = null
        ActivityThreadPatcher.restore()
    }
}
