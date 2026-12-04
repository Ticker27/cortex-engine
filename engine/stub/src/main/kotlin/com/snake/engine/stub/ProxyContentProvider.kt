package com.snake.engine.stub

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.snake.engine.api.EngineContract
import com.snake.engine.core.ProxyBridge

/**
 * Bootstrap channel for a slot process.
 *
 * A ContentProvider is created by the framework before Application.onCreate and
 * before any service can be bound, which makes it the only place a freshly
 * forked slot can receive its configuration without racing its own startup.
 */
abstract class ProxyContentProvider : ContentProvider() {

    abstract val slotId: Int

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? =
        ProxyBridge.onProviderCall(method, arg, extras) ?: super.call(method, arg, extras)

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

    class P0 : ProxyContentProvider() { override val slotId get() = 0 }
    class P1 : ProxyContentProvider() { override val slotId get() = 1 }
    class P2 : ProxyContentProvider() { override val slotId get() = 2 }
    class P3 : ProxyContentProvider() { override val slotId get() = 3 }

    companion object {
        /** authority(slot) must match the manifest; single source of truth. */
        fun authorityFor(slotId: Int): String = "${authorityPrefix}${slotId}"
        const val authorityPrefix = "com.snake.proxy_content_provider_"
    }
}
