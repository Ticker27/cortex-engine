package com.cortex.engine.core.va

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.EngineLog

/**
 * Owns the guest's package records — the Cortex counterpart of
 * `VPackageManagerService`.
 *
 * Everything the framework asks about the guest is answered here, from a record
 * the engine built itself. Nothing is borrowed from the host's PackageManager,
 * which has never heard of the guest package.
 */
object VPackageManagerService {

    private const val TAG = "Cortex.VPMS"

    @Volatile
    private var record: VPackageRecord? = null

    @Volatile
    private var packageInfo: PackageInfo? = null

    fun install(context: Context, config: ClientConfig): VPackageRecord? {
        val parsed = VPackageParser.parse(context, config) ?: run {
            EngineLog.e(TAG, "cannot parse ${config.packageName}")
            return null
        }
        val appInfo = com.cortex.engine.core.activity.GuestAppInfo.current()
            ?: com.cortex.engine.core.activity.GuestAppInfo.build(config)
        val info = parsed.toPackageInfo(appInfo)

        record = parsed
        packageInfo = info
        EngineLog.i(
            TAG,
            "installed ${parsed.packageName} v${parsed.versionName} " +
                "(a=${parsed.activities.size} s=${parsed.services.size} " +
                "p=${parsed.providers.size} r=${parsed.receivers.size})",
        )
        return parsed
    }

    fun current(): VPackageRecord? = record

    fun packageInfo(): PackageInfo? = packageInfo

    /** `getPackageInfo(guestPkg, flags)` — flags are honoured for components. */
    fun packageInfoFor(flags: Int): PackageInfo? {
        val base = packageInfo ?: return null
        if (flags == 0) return base
        val copy = PackageInfo().apply {
            packageName = base.packageName
            versionName = base.versionName
            versionCode = base.versionCode
            longVersionCode = base.longVersionCode
            applicationInfo = base.applicationInfo
            if (flags and android.content.pm.PackageManager.GET_ACTIVITIES != 0) activities = base.activities
            if (flags and android.content.pm.PackageManager.GET_SERVICES != 0) services = base.services
            if (flags and android.content.pm.PackageManager.GET_PROVIDERS != 0) providers = base.providers
            if (flags and android.content.pm.PackageManager.GET_RECEIVERS != 0) receivers = base.receivers
        }
        return copy
    }

    fun applicationInfo(): ApplicationInfo? = packageInfo?.applicationInfo

    fun activityInfo(className: String): ActivityInfo? =
        packageInfo?.activities?.firstOrNull { it.name == className }

    fun providerInfo(className: String): android.content.pm.ProviderInfo? =
        packageInfo?.providers?.firstOrNull { it.name == className }

    /** `resolveActivity` / `resolveIntent` for the guest package. */
    fun resolve(intent: Intent): ResolveInfo? {
        val info = packageInfo ?: return null
        val component = intent.component
        val target = when {
            component != null -> info.activities?.firstOrNull { it.name == component.className }
            intent.action == Intent.ACTION_MAIN -> info.activities?.firstOrNull()
            else -> info.activities?.firstOrNull { it.name == intent.component?.className }
        } ?: return null
        return ResolveInfo().apply {
            activityInfo = target
            filter = null
            priority = 0
        }
    }

    /** `queryIntentActivities` for the guest package. */
    fun queryActivities(intent: Intent): List<ResolveInfo> {
        val info = packageInfo ?: return emptyList()
        val all = info.activities ?: return emptyList()
        return all.map { ResolveInfo().apply { activityInfo = it; priority = 0 } }
    }

    internal fun reset() {
        record = null
        packageInfo = null
    }
}
