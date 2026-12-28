package com.cortex.engine.core.activity

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.ClientConfig
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineLog
import com.cortex.engine.core.apps.AppInstaller
import com.cortex.engine.core.client.SlotManagerClient

/**
 * Launches a guest app into a slot.
 *
 * Call flow:
 *
 * ```
 * GuestLauncher.launch(context, packageName)
 *   ├─ SlotManagerClient.acquire(packageName)      [binder to :engine]
 *   │    └─ SlotAllocator.acquire → token + slotId
 *   ├─ build ClientConfig for the acquired slot
 *   ├─ attach(config)                              [content:// provider → :pN process]
 *   │    └─ ProxyContentProvider.onCreate → Engine.onClientAttached
 *   └─ startActivity(stub ProxyActivity)            [launches guest in :pN]
 *        └─ EngineInstrumentation.newActivity → guest class loader
 * ```
 *
 * If no slot is free, [SlotManagerClient.acquire] returns null and the launch
 * fails with a clear log. We do not queue: a full sandbox is a full sandbox.
 */
object GuestLauncher {

    private const val TAG = "Cortex.Launcher"

    /**
     * Launch [packageName] into a free slot.
     *
     * @return the slot id on success, or -1 if no slot is available or the
     *         package is not installed.
     */
    fun launch(context: Context, packageName: String): Int {
        if (!com.cortex.engine.core.apps.PackageRepository.isInstalled(packageName)) {
            EngineLog.e(TAG, "package $packageName is not installed")
            return -1
        }

        // 1. Acquire a slot from the server.
        val client = SlotManagerClient(context)
        val acquired = client.acquire(packageName) ?: run {
            EngineLog.w(TAG, "no free slot for $packageName")
            return -1
        }

        val slot = acquired.slot
        val token = acquired.token
        val processName = "${Engine.SLOT_PROCESS_PREFIX}${slot.id}"

        // 2. Build the ClientConfig for this slot.
        val config = ClientConfig.forSlot(
            packageName = packageName,
            processName = processName,
            slotId = slot.id,
            userId = com.cortex.engine.core.apps.PackageRepository.getUid(packageName) ?: 0,
            appId = 10000 + slot.id,
            dataDir = com.cortex.engine.core.storage.RootLayout.guestDataDir(
                com.cortex.engine.core.apps.PackageRepository.getUid(packageName) ?: 0,
                packageName,
            ).absolutePath,
            sourceDir = com.cortex.engine.core.storage.RootLayout.guestApk(packageName).absolutePath,
            nativeLibDir = com.cortex.engine.core.storage.RootLayout.guestLibDir(packageName).absolutePath,
            guestDataDir = com.cortex.engine.core.storage.RootLayout.guestDataPath(packageName),
            slotToken = token,
        )

        // 3. Attach the slot process: send the config through the provider.
        attach(context, slot.id, config)

        // 4. Launch the stub ProxyActivity in the slot process. This is what
        //    causes the system to fork the :pN process and start the guest.
        launchStub(context, slot.id, packageName, token)

        EngineLog.i(TAG, "launched $packageName into slot ${slot.id}")
        return slot.id
    }

    /**
     * Send the attach payload to the slot process via its content provider.
     * The provider's `call()` method writes the config to a shared location;
     * the slot process reads it in `onCreate` and calls
     * [Engine.onClientAttached].
     */
    private fun attach(context: Context, slotId: Int, config: ClientConfig) {
        val authority = EngineContract.proxyAuthority(context.packageName, slotId)
        val uri = Uri.parse("content://$authority/attach")

        val extras = android.os.Bundle().apply {
            putInt(EngineContract.KEY_CONTRACT_VERSION, EngineContract.VERSION)
            putInt(EngineContract.KEY_SLOT_ID, slotId)
            putLong(EngineContract.KEY_SLOT_TOKEN, config.slotToken)
            putString(EngineContract.KEY_SLOT_PACKAGE, config.packageName)
            // The full config is written to a file that the provider reads.
            val configPath = com.cortex.engine.core.storage.RootLayout
                .systemDir()
                .resolve("slot_${slotId}_config.bin")
            runCatching {
                configPath.writeBytes(config.toBytes())
            }.onFailure {
                EngineLog.e(TAG, "failed to write attach config for slot $slotId", it)
            }
        }

        runCatching {
            context.contentResolver.call(uri, EngineContract.METHOD_ATTACH, null, extras)
        }.onFailure {
            EngineLog.e(TAG, "attach call failed for slot $slotId", it)
        }
    }

    /**
     * Start the stub ProxyActivity in the slot process. The stub Activity is
     * declared in the manifest for every slot; starting it causes the system
     * to fork the slot process and run the attach sequence.
     */
    private fun launchStub(context: Context, slotId: Int, packageName: String, token: Long) {
        val intent = Intent(context, Class.forName("com.cortex.engine.stub.ProxyActivity\$P$slotId"))
            .apply {
                setPackage(context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra(EngineContract.EXTRA_SLOT_ID, slotId)
                putExtra(EngineContract.EXTRA_SLOT_TOKEN, token)
                putExtra(EngineContract.EXTRA_GUEST_PACKAGE, packageName)
            }

        runCatching {
            context.startActivity(intent)
        }.onFailure {
            EngineLog.e(TAG, "failed to launch stub for slot $slotId", it)
        }
    }

    /**
     * Release a slot and stop the guest.
     *
     * @return true when the slot was released (token matched).
     */
    fun stop(context: Context, slotId: Int, token: Long): Boolean {
        return SlotManagerClient(context).release(slotId, token)
    }

    /**
     * List the current slot states.
     */
    fun listSlots(context: Context): List<SlotManagerClient.SlotState> {
        return SlotManagerClient(context).list()
    }
}
