package com.cortex.engine;

/**
 * Engine -> Host event callback (Master Architecture §10).
 * Sequence numbers are monotonic per engine process lifetime.
 */
oneway interface IVortexEventCallback {
    void onEvent(String eventType, String detail, long sequence, long timestampMonotonicNanos);
}
