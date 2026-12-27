import 'package:flutter/services.dart';

/// Typed Dart client for the Kotlin Host (Master Architecture §9.4).
///
/// Channel names and error codes are contract values: they must stay in sync
/// with MainActivity.kt, VortexProtocol.kt and vortex_types.h.
/// tools/audit.py enforces the alignment. Dart FFI is never used here —
/// in the isolated profile Dart reaches the engine only through this API.
const int kVortexProtocolVersion = 1;
const int kVortexCapabilities =
    0x1 | 0x2 | 0x4; // ENGINE_LIFECYCLE | SESSION_LIFECYCLE | EVENT_CALLBACK

const Map<int, String> kVortexErrorNames = {
  0: 'OK',
  1: 'INVALID_ARGUMENT',
  2: 'INVALID_STATE',
  3: 'NOT_FOUND',
  4: 'ALREADY_EXISTS',
  5: 'CAPACITY_EXCEEDED',
  6: 'VERSION_MISMATCH',
  7: 'INTERNAL',
  8: 'NOT_INITIALIZED',
};

String _string(Map<Object?, Object?> map, String key, String fallback) {
  final value = map[key];
  return value == null ? fallback : '$value';
}

int _int(Map<Object?, Object?> map, String key, int fallback) {
  final value = map[key];
  return value is int ? value : fallback;
}

class EngineSnapshot {
  const EngineSnapshot({
    required this.connected,
    required this.protocolVersion,
    required this.capabilities,
    required this.engineState,
    this.bindError,
    this.nativeLoadError,
    this.eventDiagnostics,
  });

  final bool connected;
  final int protocolVersion;
  final int capabilities;
  final String engineState;

  /// Binder diagnostics from the host client (attempts/disconnects/lastError).
  final String? bindError;

  /// Failure to load libvcore.so inside :engine, if any.
  final String? nativeLoadError;

  /// Event queue/dispatcher state inside :engine (Phase 05 diagnostics).
  final String? eventDiagnostics;

  factory EngineSnapshot.fromMap(Map<Object?, Object?> map) => EngineSnapshot(
        connected: map['connected'] == true,
        protocolVersion: _int(map, 'protocolVersion', -1),
        capabilities: _int(map, 'capabilities', 0),
        engineState: _string(map, 'engineState', 'UNKNOWN'),
        bindError: map['bindError'] == null ? null : '${map['bindError']}',
        nativeLoadError:
            map['nativeLoadError'] == null ? null : '${map['nativeLoadError']}',
        eventDiagnostics: map['eventDiagnostics'] == null
            ? null
            : '${map['eventDiagnostics']}',
      );
}

class EngineResult {
  const EngineResult({
    required this.errorCode,
    required this.errorName,
    required this.engineState,
    this.sessionState,
    this.error,
    this.nativeLoadError,
  });

  final int errorCode;
  final String errorName;
  final String engineState;
  final String? sessionState;
  final String? error;
  final String? nativeLoadError;

  bool get ok => errorCode == 0;

  factory EngineResult.fromMap(Map<Object?, Object?> map) {
    final code = _int(map, 'errorCode', -1);
    return EngineResult(
      errorCode: code,
      errorName:
          _string(map, 'errorName', kVortexErrorNames[code] ?? 'UNKNOWN($code)'),
      engineState: _string(map, 'engineState', 'UNKNOWN'),
      sessionState: map['sessionState'] == null
          ? null
          : '${map['sessionState']}',
      error: map['error'] == null ? null : '${map['error']}',
    );
  }
}

class EngineEvent {
  const EngineEvent({
    required this.type,
    required this.detail,
    required this.sequence,
  });

  final String type;
  final String detail;
  final int sequence;

  factory EngineEvent.fromMap(Map<Object?, Object?> map) => EngineEvent(
        type: _string(map, 'type', 'UNKNOWN'),
        detail: _string(map, 'detail', ''),
        sequence: _int(map, 'sequence', -1),
      );
}

class SessionFile {
  const SessionFile({required this.path, required this.sizeBytes});

  final String path;
  final int sizeBytes;

  factory SessionFile.fromLine(String line) {
    final parts = line.split('\t');
    return SessionFile(
      path: parts.first,
      sizeBytes: parts.length > 1 ? int.tryParse(parts[1]) ?? 0 : 0,
    );
  }
}

class SessionFileReadResult {
  const SessionFileReadResult({
    required this.ok,
    required this.errorName,
    required this.content,
    required this.engineState,
  });

  final bool ok;
  final String errorName;
  final String content;
  final String engineState;
}

class SessionFileListResult {
  const SessionFileListResult({
    required this.ok,
    required this.errorName,
    required this.files,
    required this.engineState,
  });

  final bool ok;
  final String errorName;
  final List<SessionFile> files;
  final String engineState;
}

class EngineClient {
  static const MethodChannel _channel =
      MethodChannel('com.cortex/engine');
  static const EventChannel _events = EventChannel('com.cortex/events');

  Stream<EngineEvent> get events => _events
      .receiveBroadcastStream()
      .map((event) => EngineEvent.fromMap(event as Map<Object?, Object?>));

  Future<Map<Object?, Object?>> _invoke(String method,
      [Map<String, Object?>? arguments]) async {
    final raw = await _channel.invokeMethod<Object?>(method, arguments);
    if (raw is Map<Object?, Object?>) return raw;
    if (raw is Map) return raw.cast<Object?, Object?>();
    return const <Object?, Object?>{};
  }

  Future<EngineSnapshot> status() async =>
      EngineSnapshot.fromMap(await _invoke('getStatus'));

  Future<EngineResult> _call(String method, [String? sessionId]) async {
    final map = await _invoke(
      method,
      sessionId == null ? null : {'sessionId': sessionId},
    );
    return EngineResult.fromMap(map);
  }

  Future<EngineResult> initialize() => _call('initialize');
  Future<EngineResult> shutdown() => _call('shutdown');
  Future<EngineResult> createSession(String id) => _call('createSession', id);
  Future<EngineResult> startSession(String id) => _call('startSession', id);
  Future<EngineResult> pauseSession(String id) => _call('pauseSession', id);
  Future<EngineResult> resumeSession(String id) => _call('resumeSession', id);
  Future<EngineResult> stopSession(String id) => _call('stopSession', id);
  Future<EngineResult> destroySession(String id) =>
      _call('destroySession', id);
  Future<EngineResult> sessionState(String id) =>
      _call('getSessionState', id);

  Future<EngineResult> writeSessionFile(
    String id,
    String filePath,
    String content,
  ) async {
    final map = await _invoke('writeSessionFile', {
      'sessionId': id,
      'path': filePath,
      'content': content,
    });
    return EngineResult.fromMap(map);
  }

  Future<EngineResult> deleteSessionFile(String id, String filePath) async {
    final map = await _invoke('deleteSessionFile', {
      'sessionId': id,
      'path': filePath,
    });
    return EngineResult.fromMap(map);
  }

  Future<SessionFileReadResult> readSessionFile(
    String id,
    String filePath,
  ) async {
    final map = await _invoke('readSessionFile', {
      'sessionId': id,
      'path': filePath,
    });
    final engineState = _string(map, 'engineState', 'UNKNOWN');
    final raw = _string(map, 'content', 'ERROR\tINTERNAL');
    if (raw.startsWith('ERROR\t')) {
      return SessionFileReadResult(
        ok: false,
        errorName: raw.substring(6).split('\n').first,
        content: '',
        engineState: engineState,
      );
    }
    return SessionFileReadResult(
      ok: true,
      errorName: 'OK',
      content: raw.startsWith('OK\n') ? raw.substring(3) : raw,
      engineState: engineState,
    );
  }

  Future<SessionFileListResult> listSessionFiles(String id) async {
    final map = await _invoke('listSessionFiles', {'sessionId': id});
    final engineState = _string(map, 'engineState', 'UNKNOWN');
    final raw = _string(map, 'files', 'ERROR\tINTERNAL');
    if (raw.startsWith('ERROR\t')) {
      return SessionFileListResult(
        ok: false,
        errorName: raw.substring(6).split('\n').first,
        files: const [],
        engineState: engineState,
      );
    }
    final files = raw.isEmpty
        ? const <SessionFile>[]
        : raw
            .split('\n')
            .where((line) => line.isNotEmpty)
            .map(SessionFile.fromLine)
            .toList();
    return SessionFileListResult(
      ok: true,
      errorName: 'OK',
      files: files,
      engineState: engineState,
    );
  }
}
