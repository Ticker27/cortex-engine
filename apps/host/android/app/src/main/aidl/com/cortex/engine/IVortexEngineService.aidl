package com.cortex.engine;

import com.cortex.engine.IVortexEventCallback;
import com.cortex.engine.VortexEngineConfig;

/**
 * Typed, versioned IPC contract between Host process and :engine process
 * (Master Architecture §9.1). State-changing calls return a vortex_status_t
 * error code from the C ABI (see VortexErrorCodes); no Bundle is used as the
 * data model and no native handle ever crosses Binder.
 */
interface IVortexEngineService {
    int getProtocolVersion();
    int getCapabilities();
    String getEngineStatus();
    String getNativeLoadError();
    String getEventDiagnostics();

    int initialize(in VortexEngineConfig config);
    int shutdown();

    int createSession(String sessionId);
    int startSession(String sessionId);
    int pauseSession(String sessionId);
    int resumeSession(String sessionId);
    int stopSession(String sessionId);
    int destroySession(String sessionId);
    String getSessionState(String sessionId);

    int writeSessionFile(String sessionId, String path, String content);
    String readSessionFile(String sessionId, String path);
    String listSessionFiles(String sessionId);
    int deleteSessionFile(String sessionId, String path);

    void registerCallback(IVortexEventCallback callback);
    void unregisterCallback(IVortexEventCallback callback);
}
