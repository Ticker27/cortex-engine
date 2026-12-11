package com.cortex.engine.core.va

import android.content.Context
import android.content.pm.PackageManager
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.apps.PackageConf

/**
 * Parses an installed APK into a [VPackageRecord].
 *
 * `GET_*` flags matter: without `GET_PROVIDERS`/`GET_SERVICES` the archive parse
 * returns an empty component list, and the guest then believes it has no
 * providers (that also means its native libraries are never mapped).
 */
object VPackageParser {

    private const val TAG = "Cortex.VPackageParser"

    const val FLAGS = PackageManager.GET_ACTIVITIES or
        PackageManager.GET_SERVICES or
        PackageManager.GET_PROVIDERS or
        PackageManager.GET_RECEIVERS or
        PackageManager.GET_META_DATA

    fun parse(context: Context, config: ClientConfig): VPackageRecord? {
        val info = runCatching {
            context.packageManager.getPackageArchiveInfo(config.sourceDir, FLAGS)
        }.onFailure { EngineLog.w(TAG, "archive parse failed for ${config.packageName}", it) }
            .getOrNull() ?: return null

        val stored = runCatching { PackageConf.read(context, config.packageName) }.getOrNull()
        val app = info.applicationInfo

        return VPackageRecord(
            packageName = info.packageName ?: config.packageName,
            codePath = config.sourceDir,
            nativeLibraryDir = config.nativeLibDir,
            dataDir = config.dataDir,
            versionName = info.versionName ?: "0",
            versionCode = info.longVersionCode,
            applicationClass = app?.className ?: stored?.applicationClass.orEmpty(),
            activities = info.activities?.map {
                VComponentInfo(it.name, it.exported, it.processName.orEmpty())
            }.orEmpty(),
            services = info.services?.map {
                VComponentInfo(it.name, it.exported, it.processName.orEmpty())
            }.orEmpty(),
            providers = info.providers?.map {
                VProviderInfo(it.name, it.authority.orEmpty(), it.exported, it.processName.orEmpty())
            }.orEmpty(),
            receivers = info.receivers?.map {
                VComponentInfo(it.name, it.exported, it.processName.orEmpty())
            }.orEmpty(),
        ).also {
            EngineLog.i(
                TAG,
                "parsed ${it.packageName}: activities=${it.activities.size} services=${it.services.size} " +
                    "providers=${it.providers.size} receivers=${it.receivers.size}",
            )
        }
    }
}
