package com.cortex.engine.core

import android.app.Application
import android.content.Context
import android.os.Build
import com.cortex.engine.api.EngineRole
import com.cortex.engine.api.IEngine
import com.cortex.engine.api.IServiceRegistry
import com.cortex.engine.api.ISlotAllocator
import com.cortex.engine.api.IIoPolicy
import com.cortex.engine.api.IHookRegistry
import com.cortex.engine.api.InMemoryServiceRegistry
import com.cortex.engine.api.SlotAllocator
import com.cortex.engine.core.apps.GuestClassLoaders
import com.cortex.engine.core.apps.PackageRepository

/**
 * Single entry point for every process of the host app.
 *
 * Call [install] from `Application.attachBaseContext`; it is idempotent and
 * resolves the process role from the real process name, not from a manifest
 * flag — a process that lies about its role is the fastest way to corrupt a
 * slot.
 */
object Engine : IEngine {

    const val ENGINE_PROCESS_SUFFIX = ":engine"
    const val SLOT_PROCESS_PREFIX = ":p"

    /** Number of simultaneously running guest apps. Keep in sync with the stub manifest. */
    const val SLOT_COUNT = 4

    private const val TAG = "Cortex.Engine"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var installed: Boolean = false

    @Volatile
    override var role: EngineRole = EngineRole.MAIN
        private set

    @Volatile
    var processName: String = ""
        private set

    val registry: IServiceRegistry = InMemoryServiceRegistry()

    /**
     * The slot pool. The pure allocator from `engine/api` is the single
     * authority — every process talks to it through the control plane, never
     * through a private copy.
     */
    private val allocator: SlotAllocator by lazy { SlotAllocator(SLOT_COUNT, SLOT_PROCESS_PREFIX) }

    val slots: ISlotAllocator get() = allocator
    val io: IIoPolicy by lazy { IoPolicyImpl() }
    val hooks: IHookRegistry by lazy { HookRegistryImpl() }

    val context: Context
        get() = appContext ?: error("Engine.install() was never called")

    override val isInstalled: Boolean
        get() = installed

    override fun install(context: Any) {
        val ctx = context as? Context ?: error("install() expects a Context")
        install(ctx)
    }

    @Synchronized
    fun install(context: Context) {
        if (installed) return

        // In Application.attachBaseContext the application context is still null,
        // so keep the context we were handed and upgrade it later.
        val app = context.applicationContext ?: context
        appContext = app
        processName = resolveProcessName(app)
        role = roleOf(processName)

        // Layout migration first: it deletes legacy trees, and the log sink must
        // not live under one of them (it used to sit in `files/virtual/logs`,
        // which migrate wiped on every boot — the log died the moment it was
        // written).
        com.cortex.engine.core.storage.RootLayout.migrate(app)
        EngineLog.install(app)
        Native.init(Build.VERSION.SDK_INT)

        // Every process needs the index: the UI lists apps, the engine resolves
        // them, and a slot process must not re-read it from disk mid-launch.
        PackageRepository.load(app)

        when (role) {
            EngineRole.SERVER -> EngineServer.start(app)
            EngineRole.CLIENT -> ClientBootstrap.awaitAttach()
            EngineRole.MAIN -> Unit
        }

        installed = true
        EngineLog.i(TAG, "installed: process=$processName role=$role")
    }

    override fun registry(): IServiceRegistry = registry

    fun roleOf(process: String): EngineRole = when {
        process.endsWith(ENGINE_PROCESS_SUFFIX) -> EngineRole.SERVER
        SLOT_PROCESS_RE.matches(process) -> EngineRole.CLIENT
        else -> EngineRole.MAIN
    }

    private fun resolveProcessName(context: Context): String {
        // API 28+: the platform reports the real process name the app was forked as.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Application.getProcessName()
        }
        // minSdk is 28, so the branch above always wins; kept as documentation of
        // the lower bound rather than a silent null.
        return context.packageName
    }

    private val SLOT_PROCESS_RE = Regex(""".*:p(\d+)$""")

    /** Payload the client process was booted with, null outside CLIENT. */
    var clientConfig: ClientConfig? = null
        internal set

    /** Called by stub code once the server hands over the config. */
    internal fun onClientAttached(config: ClientConfig) {
        clientConfig = config
        ClientBootstrap.attach(config)
    }

    internal fun reset() {
        installed = false
        appContext = null
        role = EngineRole.MAIN
        processName = ""
        clientConfig = null
        ClientBootstrap.reset()
        allocator.reset()
        com.cortex.engine.core.activity.GuestApplication.reset()
        io.clear()
        (hooks as? HookRegistryImpl)?.reset()
        PackageRepository.reset()
        GuestClassLoaders.reset()
    }
}
