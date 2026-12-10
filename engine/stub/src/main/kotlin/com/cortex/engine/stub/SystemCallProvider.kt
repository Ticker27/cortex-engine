package com.cortex.engine.stub

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.Engine
import com.cortex.engine.core.EngineBundles
import com.cortex.engine.core.EngineServer

/**
 * Server-side endpoint for binder resolution.
 *
 * Lives in the `:engine` process. Clients ask for a service by name and get a
 * binder back — no AIDL, no ServiceManager wrapper, no per-service bootstrapping.
 */
class SystemCallProvider : ContentProvider() {

    private val tag = "Cortex.SystemCall"

    override fun onCreate(): Boolean {
        Engine.install(requireNotNull(context))
        Log.i(tag, "provider ready, role=${Engine.role}")
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        // Reference server protocol: method "VM", request key "_S_|_server_name_",
        // reply key "_S_|_server_". Unparceling needs the caller's classloader.
        if (method != EngineContract.METHOD_SERVER) {
            return super.call(method, arg, extras)
        }
        if (extras != null) {
            extras.classLoader = javaClass.classLoader
        }

        val name = extras?.getString(EngineContract.KEY_SERVER_NAME)
            ?: arg
            ?: return null

        val binder = Engine.registry.resolve(name) as? IBinder
        Log.d(tag, "VM $name -> ${binder != null}")
        if (binder == null) {
            return null
        }

        return Bundle().apply {
            putBinder(EngineContract.KEY_SERVER_BINDER, binder)
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
