import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'engine_client.dart';

/// Host shell for the Cortex Engine vertical slice (Phase 02–04 skeleton):
/// engine status, explicit lifecycle controls, managed-session controls and
/// the ordered event stream. Every action surfaces the structured error
/// code returned across the IPC boundary; nothing fails silently.
class EngineScreen extends StatefulWidget {
  const EngineScreen({super.key});

  @override
  State<EngineScreen> createState() => _EngineScreenState();
}

class _EngineScreenState extends State<EngineScreen> {
  final EngineClient _client = EngineClient();
  final TextEditingController _sessionIdController =
      TextEditingController(text: 'demo-session');
  final TextEditingController _filePathController =
      TextEditingController(text: 'hello.txt');
  final TextEditingController _fileContentController = TextEditingController(
    text: 'Hello Cortex Engine',
  );

  StreamSubscription<EngineEvent>? _subscription;
  EngineSnapshot? _snapshot;
  EngineResult? _lastResult;
  final List<EngineEvent> _events = [];
  String? _error;
  bool _busy = false;
  List<SessionFile> _sessionFiles = const [];
  String? _workspaceMessage;

  @override
  void initState() {
    super.initState();
    _subscription = _client.events.listen((event) {
      if (!mounted) return;
      setState(() {
        _events.add(event);
        if (_events.length > 100) _events.removeAt(0);
      });
      _refresh();
    }, onError: (Object _) {/* stream errors surface via getStatus */});
    _refresh();
  }

  @override
  void dispose() {
    _subscription?.cancel();
    _sessionIdController.dispose();
    _filePathController.dispose();
    _fileContentController.dispose();
    super.dispose();
  }

  String get _sessionId => _sessionIdController.text.trim();

  Future<void> _refresh() async {
    try {
      final snapshot = await _client.status();
      if (!mounted) return;
      setState(() {
        _snapshot = snapshot;
        _error = null;
      });
    } on PlatformException catch (e) {
      if (!mounted) return;
      setState(() => _error = '${e.code}: ${e.message ?? ''}');
    }
  }

  Future<void> _run(Future<EngineResult> Function() action) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      final result = await action();
      if (!mounted) return;
      setState(() {
        _lastResult = result;
        _error = null;
      });
    } on PlatformException catch (e) {
      if (!mounted) return;
      setState(() => _error = '${e.code}: ${e.message ?? ''}');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
    await _refresh();
    await _refreshWorkspace(quiet: true);
  }

  Future<void> _refreshWorkspace({bool quiet = false}) async {
    try {
      final result = await _client.listSessionFiles(_sessionId);
      if (!mounted) return;
      setState(() {
        if (result.ok) {
          _sessionFiles = result.files;
          if (!quiet) {
            _workspaceMessage =
                '${result.files.length} file(s) in this session';
          }
        } else {
          _sessionFiles = const [];
          if (!quiet) {
            _workspaceMessage =
                'Workspace: ${result.errorName} — create the session first';
          }
        }
      });
    } on PlatformException catch (e) {
      if (mounted && !quiet) {
        setState(() => _workspaceMessage = '${e.code}: ${e.message ?? ''}');
      }
    }
  }

  Future<void> _runFile(
    Future<EngineResult> Function() action,
    String successMessage,
  ) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      final result = await action();
      if (!mounted) return;
      setState(() {
        _lastResult = result;
        _error = null;
        _workspaceMessage = result.ok
            ? successMessage
            : '${result.errorName} (${result.errorCode})';
      });
    } on PlatformException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = '${e.code}: ${e.message ?? ''}';
        _workspaceMessage = _error;
      });
    } finally {
      if (mounted) setState(() => _busy = false);
    }
    await _refreshWorkspace(quiet: true);
    await _refresh();
  }

  Future<void> _loadWorkspaceFile(String filePath) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      final result = await _client.readSessionFile(_sessionId, filePath);
      if (!mounted) return;
      setState(() {
        if (result.ok) {
          _filePathController.text = filePath;
          _fileContentController.text = result.content;
          _workspaceMessage = 'Loaded $filePath';
        } else {
          _workspaceMessage = 'Load failed: ${result.errorName}';
        }
      });
    } on PlatformException catch (e) {
      if (!mounted) return;
      setState(() => _workspaceMessage = '${e.code}: ${e.message ?? ''}');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  String _capabilityText(int capabilities) {
    final names = <String>[
      if (capabilities & 0x1 != 0) 'engine-lifecycle',
      if (capabilities & 0x2 != 0) 'session-lifecycle',
      if (capabilities & 0x4 != 0) 'event-callback',
    ];
    return names.isEmpty ? '(none)' : names.join(', ');
  }

  @override
  Widget build(BuildContext context) {
    final snapshot = _snapshot;
    final result = _lastResult;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Cortex Engine'),
        actions: [
          if (_busy)
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 16),
              child: SizedBox(
                width: 18,
                height: 18,
                child: CircularProgressIndicator(strokeWidth: 2),
              ),
            ),
          IconButton(onPressed: _busy ? null : _refresh, icon: const Icon(Icons.refresh)),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (_error != null)
            Card(
              color: Theme.of(context).colorScheme.errorContainer,
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Text(_error!),
              ),
            ),
          _KeyValueCard(rows: {
            'connection': snapshot == null
                ? '…'
                : (snapshot.connected ? 'connected (:engine)' : 'UNAVAILABLE'),
            'protocol': snapshot == null
                ? '…'
                : 'v${snapshot.protocolVersion} (expected v$kVortexProtocolVersion)',
            'capabilities': snapshot == null
                ? '…'
                : _capabilityText(snapshot.capabilities),
            'engine state': snapshot?.engineState ?? '…',
            if (snapshot?.nativeLoadError != null)
              'native load error': snapshot!.nativeLoadError!,
            if (snapshot?.bindError != null)
              'bind diagnostics': snapshot!.bindError!,
            if (snapshot?.eventDiagnostics != null)
              'event diagnostics': snapshot!.eventDiagnostics!,
          }),
          const SizedBox(height: 16),
          Text('Engine', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton(
                onPressed: _busy ? null : () => _run(_client.initialize),
                child: const Text('Initialize'),
              ),
              FilledButton.tonal(
                onPressed: _busy ? null : () => _run(_client.shutdown),
                child: const Text('Shutdown'),
              ),
            ],
          ),
          const SizedBox(height: 24),
          Text('Managed session', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          TextField(
            controller: _sessionIdController,
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              labelText: 'session ID',
              isDense: true,
            ),
            onChanged: (_) {
              if (_sessionFiles.isNotEmpty || _workspaceMessage != null) {
                setState(() {
                  _sessionFiles = const [];
                  _workspaceMessage = null;
                });
              }
            },
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton(
                onPressed: _busy ? null : () => _run(() => _client.createSession(_sessionId)),
                child: const Text('Create'),
              ),
              FilledButton.tonal(
                onPressed: _busy ? null : () => _run(() => _client.startSession(_sessionId)),
                child: const Text('Start'),
              ),
              FilledButton.tonal(
                onPressed: _busy ? null : () => _run(() => _client.pauseSession(_sessionId)),
                child: const Text('Pause'),
              ),
              FilledButton.tonal(
                onPressed: _busy ? null : () => _run(() => _client.resumeSession(_sessionId)),
                child: const Text('Resume'),
              ),
              FilledButton.tonal(
                onPressed: _busy ? null : () => _run(() => _client.stopSession(_sessionId)),
                child: const Text('Stop'),
              ),
              OutlinedButton(
                onPressed: _busy ? null : () => _run(() => _client.destroySession(_sessionId)),
                child: const Text('Destroy'),
              ),
              OutlinedButton(
                onPressed: _busy ? null : () => _run(() => _client.sessionState(_sessionId)),
                child: const Text('State'),
              ),
            ],
          ),
          if (result != null) ...[
            const SizedBox(height: 16),
            _KeyValueCard(rows: {
              'result': '${result.errorName} (${result.errorCode})',
              'engine state': result.engineState,
              if (result.sessionState != null) 'session state': result.sessionState!,
              if (result.error != null) 'error': result.error!,
              if (result.nativeLoadError != null)
                'native load error': result.nativeLoadError!,
            }),
          ],
          const SizedBox(height: 24),
          Text('Workspace', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 4),
          const Text(
            'Files belong to the session above and stay on this device.',
            style: TextStyle(fontSize: 12),
          ),
          const SizedBox(height: 8),
          TextField(
            controller: _filePathController,
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              labelText: 'file path',
              hintText: 'notes/hello.txt',
              isDense: true,
            ),
          ),
          const SizedBox(height: 8),
          TextField(
            controller: _fileContentController,
            minLines: 3,
            maxLines: 6,
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              labelText: 'content',
              isDense: true,
            ),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton(
                onPressed: _busy
                    ? null
                    : () => _runFile(
                          () => _client.writeSessionFile(
                            _sessionId,
                            _filePathController.text.trim(),
                            _fileContentController.text,
                          ),
                          'Saved',
                        ),
                child: const Text('Save'),
              ),
              FilledButton.tonal(
                onPressed: _busy
                    ? null
                    : () => _loadWorkspaceFile(
                          _filePathController.text.trim(),
                        ),
                child: const Text('Load'),
              ),
              FilledButton.tonal(
                onPressed: _busy
                    ? null
                    : () => _runFile(
                          () => _client.deleteSessionFile(
                            _sessionId,
                            _filePathController.text.trim(),
                          ),
                          'Deleted',
                        ),
                child: const Text('Delete'),
              ),
              OutlinedButton(
                onPressed: _busy ? null : () => _refreshWorkspace(),
                child: const Text('Refresh'),
              ),
            ],
          ),
          if (_workspaceMessage != null) ...[
            const SizedBox(height: 8),
            Text(_workspaceMessage!, style: const TextStyle(fontSize: 12)),
          ],
          const SizedBox(height: 8),
          if (_sessionFiles.isEmpty)
            const Text('(no files yet)', style: TextStyle(fontSize: 12)),
          for (final file in _sessionFiles)
            ListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              leading: const Icon(Icons.insert_drive_file_outlined),
              title: Text(file.path),
              subtitle: Text('${file.sizeBytes} bytes'),
              onTap: _busy ? null : () => _loadWorkspaceFile(file.path),
            ),
          const SizedBox(height: 24),
          Text('Events', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: Theme.of(context).colorScheme.surfaceContainerHighest,
              borderRadius: BorderRadius.circular(12),
            ),
            child: SelectableText(
              _events.isEmpty
                  ? '(no events yet — press Initialize)'
                  : _events
                      .map((e) => '#${e.sequence} ${e.type} ${e.detail}'.trim())
                      .join('\n'),
              style: const TextStyle(
                fontFamily: 'monospace',
                fontSize: 11,
                height: 1.35,
              ),
            ),
          ),
          const SizedBox(height: 16),
          const Text(
            'Managed sessions with per-session workspace files. '
            'Guest/APK compatibility is not claimed.',
            style: TextStyle(fontSize: 12),
          ),
        ],
      ),
    );
  }
}

class _KeyValueCard extends StatelessWidget {
  const _KeyValueCard({required this.rows});

  final Map<String, String> rows;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
        child: Column(
          children: [
            for (final entry in rows.entries)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 4),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    SizedBox(
                      width: 120,
                      child: Text(
                        entry.key,
                        style: Theme.of(context).textTheme.labelMedium,
                      ),
                    ),
                    Expanded(child: Text(entry.value)),
                  ],
                ),
              ),
          ],
        ),
      ),
    );
  }
}
