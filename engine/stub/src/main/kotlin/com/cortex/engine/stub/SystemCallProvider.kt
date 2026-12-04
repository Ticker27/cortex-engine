package com.cortex.engine.stub

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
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
        if (method != EngineContract.METHOD_RESOLVE) {
            return super.call(method, arg, extras)
        }
        if (!EngineBundles.isCompatible(extras)) {
            return EngineBundles.bundleOf(
                EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_VERSION_MISMATCH
            )
        }

        val name = extras?.getString(EngineContract.KEY_SERVICE_NAME)
            ?: arg
            ?: return EngineBundles.bundleOf(
                EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_BAD_REQUEST
            )

        val binder = Engine.registry.resolve(name)
        Log.d(tag, "resolve $name -> ${binder != null}")

        if (binder == null) {
            return EngineBundles.bundleOf(
                EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_SERVICE_NOT_FOUND
            )
        }

        return EngineBundles.bundleOf(
            EngineContract.KEY_RESULT_CODE to EngineContract.RESULT_OK,
            EngineContract.KEY_SERVICE_NAME to name,
            EngineContract.KEY_SERVICE_BINDER to binder,
        )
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
