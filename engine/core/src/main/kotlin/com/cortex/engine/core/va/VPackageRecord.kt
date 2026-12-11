package com.cortex.engine.core.va

import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.ServiceInfo

/**
 * Cortex-side package record — the first slice of a real
 * `VPackageManagerService`.
 *
 * The reference keeps one serialized `PackageInfo` per installed package. Cortex
 * keeps the same information as an explicit record, so framework queries about
 * the guest can be answered from our own data instead of the host's
 * PackageManager.
 */
data class VPackageRecord(
    val packageName: String,
    val codePath: String,
    val nativeLibraryDir: String,
    val dataDir: String,
    val versionName: String,
    val versionCode: Long,
    val applicationClass: String,
    val activities: List<VComponentInfo>,
    val services: List<VComponentInfo>,
    val providers: List<VProviderInfo>,
    val receivers: List<VComponentInfo>,
) {

    /** Builds the `PackageInfo` handed to the framework for this guest. */
    fun toPackageInfo(appInfo: ApplicationInfo): PackageInfo = PackageInfo().apply {
        packageName = this@VPackageRecord.packageName
        versionName = this@VPackageRecord.versionName
        versionCode = this@VPackageRecord.versionCode.toInt()
        longVersionCode = this@VPackageRecord.versionCode
        applicationInfo = appInfo
        activities = this@VPackageRecord.activities.map { it.toActivityInfo(appInfo) }.toTypedArray()
        services = this@VPackageRecord.services.map { it.toServiceInfo(appInfo) }.toTypedArray()
        providers = this@VPackageRecord.providers.map { it.toProviderInfo(appInfo) }.toTypedArray()
        receivers = this@VPackageRecord.receivers.map { it.toActivityInfo(appInfo) }.toTypedArray()
    }
}

data class VComponentInfo(
    val name: String,
    val exported: Boolean,
    val processName: String,
) {
    fun toActivityInfo(app: ApplicationInfo): ActivityInfo = ActivityInfo().apply {
        name = this@VComponentInfo.name
        packageName = app.packageName
        processName = this@VComponentInfo.processName
        applicationInfo = app
        exported = this@VComponentInfo.exported
        enabled = true
    }

    fun toServiceInfo(app: ApplicationInfo): ServiceInfo = ServiceInfo().apply {
        name = this@VComponentInfo.name
        packageName = app.packageName
        processName = this@VComponentInfo.processName
        applicationInfo = app
        exported = this@VComponentInfo.exported
        enabled = true
    }
}

data class VProviderInfo(
    val name: String,
    val authority: String,
    val exported: Boolean,
    val processName: String,
) {
    fun toProviderInfo(app: ApplicationInfo): ProviderInfo = ProviderInfo().apply {
        name = this@VProviderInfo.name
        authority = this@VProviderInfo.authority
        packageName = app.packageName
        processName = this@VProviderInfo.processName
        applicationInfo = app
        exported = this@VProviderInfo.exported
        enabled = true
    }
}
