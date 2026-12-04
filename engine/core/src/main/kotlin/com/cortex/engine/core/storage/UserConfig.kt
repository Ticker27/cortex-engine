package com.cortex.engine.core.storage

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * User table (`system/user.conf`).
 *
 * Line format is ours, not the reference's — the file name and location are
 * mirrored, the contents are documented here so both ends agree:
 *
 *     0|owner|0
 *     id|name|flags
 */
object UserConfig {

    private const val TAG = "Cortex.UserConfig"
    private const val DEFAULT = "0|owner|0"

    private val users = ConcurrentHashMap<Int, Entry>()

    data class Entry(val id: Int, val name: String, val flags: Int)

    fun load(context: Context) {
        val file = RootLayout.userConf(context)
        if (!file.exists()) {
            file.parentFile?.mkdirs()
            file.writeText(DEFAULT + "\n")
        }

        users.clear()
        file.readLines()
            .mapNotNull { line -> line.takeIf { it.isNotBlank() && !it.startsWith("#") } }
            .forEach { line ->
                val parts = line.split('|')
                if (parts.size < 3) return@forEach
                val id = parts[0].toIntOrNull() ?: return@forEach
                users[id] = Entry(id, parts[1], parts[2].toIntOrNull() ?: 0)
            }
        Log.i(TAG, "users: ${users.keys.sorted()}")
    }

    fun of(id: Int): Entry? = users[id]

    fun all(): List<Entry> = users.values.sortedBy { it.id }
}
