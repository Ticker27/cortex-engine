package com.cortex.engine.core

/**
 * Bundle helpers shared by the stub providers.
 *
 * ContentProvider#call is the only bootstrap channel available before any
 * service binding exists, so both ends must agree on a tiny, versioned payload.
 */
object EngineBundles {

    fun bundleOf(vararg pairs: Pair<String, Any?>): android.os.Bundle =
        android.os.Bundle().apply {
            this.putInt(com.cortex.engine.api.EngineContract.KEY_CONTRACT_VERSION,
                com.cortex.engine.api.EngineContract.VERSION)
            pairs.forEach { (key, value) ->
                when (value) {
                    null -> putString(key, null)
                    is String -> putString(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Boolean -> putBoolean(key, value)
                    is android.os.IBinder -> putBinder(key, value)
                    is android.os.Parcelable -> putParcelable(key, value)
                    else -> error("unsupported bundle value: ${value::class.java}")
                }
            }
        }

    fun versionOf(bundle: android.os.Bundle?): Int =
        bundle?.getInt(com.cortex.engine.api.EngineContract.KEY_CONTRACT_VERSION, -1) ?: -1

    fun isCompatible(bundle: android.os.Bundle?): Boolean =
        versionOf(bundle) == com.cortex.engine.api.EngineContract.VERSION
}
