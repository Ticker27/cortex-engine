package com.cortex.engine.core.storage

import com.cortex.engine.core.EngineLog
import org.json.JSONObject
import java.io.File

/**
 * UID mapping: guest uid → host uid.
 *
 * The guest process believes it is running as a specific Android user; the
 * host process actually owns the filesystem entries. The mapping is stored in
 * the system tree (`system/uid/<guestUid>.json`) so it survives across slot
 * cycles.
 */
data class UidConfig(
    val guestUid: Int,
    val hostUid: Int,
    val label: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("guestUid", guestUid)
        .put("hostUid", hostUid)
        .put("label", label)

    companion object {
        private const val TAG = "Cortex.UidConfig"

        fun fromJson(obj: JSONObject): UidConfig = UidConfig(
            guestUid = obj.optInt("guestUid"),
            hostUid = obj.optInt("hostUid"),
            label = obj.optString("label", "uid $guestUid"),
        )

        fun load(guestUid: Int): UidConfig {
            val file = File(RootLayout.systemUidDir(), "$guestUid.json")
            if (!file.exists()) {
                return UidConfig(guestUid, hostUid = 0, label = "uid $guestUid")
            }
            return runCatching {
                fromJson(JSONObject(file.readText()))
            }.getOrElse {
                EngineLog.w(TAG, "failed to load uid $guestUid", it)
                UidConfig(guestUid, hostUid = 0, label = "uid $guestUid")
            }
        }

        fun save(config: UidConfig): Boolean {
            val file = File(RootLayout.systemUidDir(), "${config.guestUid}.json")
            return runCatching {
                file.writeText(config.toJson().toString(2))
                true
            }.getOrElse {
                EngineLog.w(TAG, "failed to save uid ${config.guestUid}", it)
                false
            }
        }
    }
}
