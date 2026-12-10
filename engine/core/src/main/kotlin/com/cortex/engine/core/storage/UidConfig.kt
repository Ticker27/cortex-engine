package com.cortex.engine.core.storage

import android.content.Context
import java.io.File

/**
 * Package → app id table (`system/uid.conf`).
 *
 * Android gives every app a uid; a sandbox has to mint its own so two slots of
 * the same package can be told apart, and so the IO policy can scope rules per
 * owner. App ids start at 10000, matching the range Android uses.
 *
 *     10001|com.example.app|0
 *     appId|packageName|userId
 */
object UidConfig {

    private const val FIRST_APP_ID = 10000

    private val entries = LinkedHashMap<String, Entry>()

    data class Entry(val appId: Int, val packageName: String, val userId: Int) {
        /** `u0_a10001`, the label the platform would print. */
        fun uidLabel(): String = "u$userId" + "_a$appId"
    }

    /** Outside `root/`: the reference keeps only the three binary conf files there. */
    private fun mapFile(context: Context): File = File(context.filesDir, "engine/uid.map")

    @Synchronized
    fun load(context: Context) {
        entries.clear()
        val file = mapFile(context)
        if (!file.exists()) return
        file.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .forEach { line ->
                val parts = line.split('|')
                if (parts.size < 3) return@forEach
                val appId = parts[0].toIntOrNull() ?: return@forEach
                entries[parts[1]] = Entry(appId, parts[1], parts[2].toIntOrNull() ?: 0)
            }
    }

    fun of(packageName: String): Entry? = entries[packageName]

    /** Assigns an app id on first install and persists the table. */
    @Synchronized
    fun assign(context: Context, packageName: String, userId: Int): Entry {
        entries[packageName]?.let { return it }

        val next = (entries.values.maxOfOrNull { it.appId } ?: FIRST_APP_ID) + 1
        val entry = Entry(next, packageName, userId)
        entries[packageName] = entry
        persist(context)
        return entry
    }

    fun release(context: Context, packageName: String) {
        synchronized(this) {
            if (entries.remove(packageName) != null) persist(context)
        }
    }

    private fun persist(context: Context) {
        val file = mapFile(context)
        file.parentFile?.mkdirs()
        file.writeText(
            entries.values.joinToString("\n") { "${it.appId}|${it.packageName}|${it.userId}" } + "\n"
        )
    }

    fun all(): List<Entry> = entries.values.toList()
}
