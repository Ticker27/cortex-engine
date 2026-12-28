package com.cortex.engine.core.storage

import com.cortex.engine.api.EngineContract
import com.cortex.engine.core.EngineLog
import org.json.JSONObject
import java.io.File

/**
 * Per-user configuration stored in `system/user/<uid>.json`.
 *
 * Each guest user is a virtual Android user with its own settings; the engine
 * keeps these in the system tree so the config survives across slot cycles
 * (the data tree is wiped on release, the system tree is not).
 */
data class UserConfig(
    val uid: Int,
    val label: String,
    val flags: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("uid", uid)
        .put("label", label)
        .put("flags", flags)

    companion object {
        private const val TAG = "Cortex.UserConfig"

        fun fromJson(obj: JSONObject): UserConfig = UserConfig(
            uid = obj.optInt("uid"),
            label = obj.optString("label", "User $uid"),
            flags = obj.optInt("flags", 0),
        )

        fun load(uid: Int): UserConfig {
            val file = File(RootLayout.systemUserDir(), "$uid.json")
            if (!file.exists()) {
                return UserConfig(uid, "User $uid")
            }
            return runCatching {
                fromJson(JSONObject(file.readText()))
            }.getOrElse {
                EngineLog.w(TAG, "failed to load user $uid", it)
                UserConfig(uid, "User $uid")
            }
        }

        fun save(config: UserConfig): Boolean {
            val file = File(RootLayout.systemUserDir(), "${config.uid}.json")
            return runCatching {
                file.writeText(config.toJson().toString(2))
                true
            }.getOrElse {
                EngineLog.w(TAG, "failed to save user ${config.uid}", it)
                false
            }
        }
    }
}
