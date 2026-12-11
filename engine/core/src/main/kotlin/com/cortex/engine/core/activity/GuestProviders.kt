package com.cortex.engine.core.activity

import android.content.ContentProvider
import android.content.Context
import android.content.pm.ProviderInfo
import android.util.Log
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.apps.GuestClassLoaders
import java.io.File

/**
 * Runs the guest's `ContentProvider`s inside the slot process.
 *
 * This is the step that actually maps a Unity game's native libraries. In a
 * stock process the platform calls `ContentProvider.attachInfo()`/`onCreate()`
 * **before** `Application.onCreate`, and games put `System.loadLibrary(...)` in
 * those providers (androidx.startup, Firebase, and their own init provider).
 * A virtual process that only runs the Application leaves every native method
 * unregistered — the first call dies with
 * `UnsatisfiedLinkError ... is the library loaded?`.
 *
 * Providers are created in the order the package declares them, which is the
 * order the platform uses.
 */
object GuestProviders {

    private const val TAG = "Cortex.GuestProviders"

    private val running = ArrayList<ContentProvider>()

    fun start(base: Context, config: ClientConfig, providers: List<String>) {
        if (running.isNotEmpty()) return
        if (providers.isEmpty()) {
            Log.w(TAG, "guest declares no providers (nothing loaded)")
            return
        }

        val loader = GuestClassLoaders.loaderFor(
            null, config.sourceDir, config.dataDir, config.nativeLibDir,
        )
        val context = GuestProviderContext(base, config, loader)

        providers.forEach { entry ->
            val authority = entry.substringBefore('|')
            val className = entry.substringAfter('|', "")
            if (className.isEmpty()) return@forEach

            runCatching {
                val info = ProviderInfo().apply {
                    this.authority = authority
                    name = className
                    packageName = config.packageName
                    applicationInfo = GuestAppInfo.current()
                }
                val provider = Class.forName(className, true, loader)
                    .getDeclaredConstructor()
                    .newInstance() as ContentProvider
                provider.attachInfo(context, info)
                provider.onCreate()
                running += provider
                Log.i(TAG, "provider ready: $className ($authority)")
            }.onFailure {
                Log.w(TAG, "provider failed: $className ($authority): ${it.javaClass.simpleName}: ${it.message}")
            }
        }
        Log.i(TAG, "providers started: ${running.size}/${providers.size}")
    }

    fun stop() {
        running.forEach { runCatching { it.shutdown() } }
        running.clear()
    }

    internal fun reset() = stop()
}

private class GuestProviderContext(
    base: Context,
    private val config: ClientConfig,
    private val loader: ClassLoader,
) : android.content.ContextWrapper(base) {

    private val appInfo by lazy { GuestAppInfo.current() }

    override fun getPackageName(): String = config.packageName
    override fun getOpPackageName(): String = config.packageName
    override fun getClassLoader(): ClassLoader = loader
    override fun getApplicationInfo() = appInfo ?: super.getApplicationInfo()
    override fun getDataDir(): File = File(config.dataDir)
    override fun getFilesDir(): File = File(config.dataDir, "files").apply { mkdirs() }
    override fun getCacheDir(): File = File(config.dataDir, "cache").apply { mkdirs() }
    override fun getCodeCacheDir(): File = File(config.dataDir, "code_cache").apply { mkdirs() }
    override fun getNoBackupFilesDir(): File = File(config.dataDir, "no_backup").apply { mkdirs() }
}
