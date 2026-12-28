import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'vcore_ffi.dart' as vcore;

/// Thin UI over the engine. Every call crosses the platform channel once and
/// returns plain data; the engine never calls back into Dart while a guest app
/// is running, so this page cannot be starved by guest code.
void main() => runApp(const CortexApp());

class CortexApp extends StatelessWidget {
  const CortexApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Cortex Engine',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF7BD88F)),
        useMaterial3: true,
      ),
      home: const DashboardPage(),
    );
  }
}

class EngineStatus {
  const EngineStatus({
    required this.role,
    required this.process,
    required this.version,
    required this.services,
    required this.slots,
    required this.busy,
    required this.native,
    required this.hook,
    required this.rules,
    required this.installed,
  });

  final String role;
  final String process;
  final int version;
  final List<String> services;
  final int slots;
  final int busy;
  final bool native;
  final bool hook;
  final int rules;
  final int installed;

  static EngineStatus fromMap(Map<Object?, Object?> map) => EngineStatus(
        role: '${map['role']}',
        process: '${map['process']}',
        version: map['version'] as int? ?? -1,
        services: (map['services'] as List<Object?>? ?? const []).map((e) => '$e').toList(),
        slots: map['slots'] as int? ?? 0,
        busy: map['busy'] as int? ?? 0,
        native: map['native'] as bool? ?? false,
        hook: map['hook'] as bool? ?? false,
        rules: map['rules'] as int? ?? 0,
        installed: map['installed'] as int? ?? 0,
      );
}

class InstalledAppView {
  const InstalledAppView({
    required this.packageName,
    required this.label,
    required this.version,
    required this.activities,
  });

  final String packageName;
  final String label;
  final String version;
  final int activities;

  static InstalledAppView fromMap(Map<Object?, Object?> map) => InstalledAppView(
        packageName: '${map['package']}',
        label: '${map['label']}',
        version: '${map['version']}',
        activities: map['activities'] as int? ?? 0,
      );
}

class EngineClient {
  static const _channel = MethodChannel('cortex/engine');

  Future<EngineStatus> status() async {
    final result = await _channel.invokeMethod<Map<Object?, Object?>>('status');
    return EngineStatus.fromMap(result ?? const {});
  }

  Future<List<InstalledAppView>> apps() async {
    final result = await _channel.invokeMethod<List<Object?>>('apps');
    return (result ?? const [])
        .whereType<Map<Object?, Object?>>()
        .map(InstalledAppView.fromMap)
        .toList();
  }

  Future<String> translate(String path) async {
    final result = await _channel.invokeMethod<String>('translate', {'path': path});
    return result ?? path;
  }

  Future<List<String>> logs() async {
    final result = await _channel.invokeMethod<List<Object?>>('logs');
    return (result ?? const []).map((e) => '$e').toList();
  }

  Future<Map<Object?, Object?>> importApp(String package) async {
    final result = await _channel.invokeMethod<Map<Object?, Object?>>(
      'import',
      {'package': package},
    );
    return result ?? const {};
  }

  Future<Map<Object?, Object?>> launch(String package, int slot) async {
    final result = await _channel.invokeMethod<Map<Object?, Object?>>(
      'launch',
      {'package': package, 'slot': slot},
    );
    return result ?? const {};
  }

  Future<Map<Object?, Object?>> launchProbe(int slot) async {
    final result = await _channel.invokeMethod<Map<Object?, Object?>>(
      'launchProbe',
      {'slot': slot},
    );
    return result ?? const {};
  }

  Future<List<Map<Object?, Object?>>> slots() async {
    final result = await _channel.invokeMethod<List<Object?>>('slots');
    return (result ?? const []).whereType<Map<Object?, Object?>>().toList();
  }

  Future<Map<Object?, Object?>> stop(int slot) async {
    final result = await _channel.invokeMethod<Map<Object?, Object?>>(
      'stop',
      {'slot': slot},
    );
    return result ?? const {};
  }
}

/// Wrapper that forwards a guest path to the native rule‑table translator.
/// The underlying FFI call was initialised in [_DashboardPageState.initState].
String vcoreTranslate(String path) => vcore.translatePath(path);

class DashboardPage extends StatefulWidget {
  const DashboardPage({super.key});

  @override
  State<DashboardPage> createState() => _DashboardPageState();
}

class _DashboardPageState extends State<DashboardPage> {
  final EngineClient _client = EngineClient();
  EngineStatus? _status;
  List<InstalledAppView> _apps = const [];
  List<Map<Object?, Object?>> _slots = const [];
  String? _error;
  String _probe = '/data/data/com.example.guest/files/db.sqlite';
  List<String> _logs = const [];
  String _importPackage = 'com.cortex.guest';
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    // Initialise the native library once. This must happen before any FFI calls.
    final lib = vcore.loadCortexLibrary();
    // Optionally you could call nativeInit or other setup here.
    _refresh();
  }

  Future<void> _refresh() async {
    try {
      final status = await _client.status();
      final apps = await _client.apps();
      final logs = await _client.logs();
      final slots = await _client.slots();
      if (!mounted) return;
      setState(() {
        _status = status;
        _apps = apps;
        _logs = logs;
        _slots = slots;
        _error = null;
      });
    } on PlatformException catch (e) {
      if (!mounted) return;
      setState(() => _error = '${e.code}: ${e.message}');
    }
  }

  Future<void> _guard(Future<void> Function() action) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await action();
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _toast(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }

  Future<void> _import() => _guard(() async {
        final result = await _client.importApp(_importPackage);
        _toast(result['ok'] == true
            ? 'imported ${result['package']}'
            : 'import failed: ${result['error'] ?? 'unknown'}');
        await _refresh();
      });

  Future<void> _launch(InstalledAppView app) => _guard(() async {
        final result = await _client.launch(app.packageName, 0);
        final reason = result['error'];
        if (result['ok'] != true && reason != null) _toast('launch failed: $reason');
      });

  Future<void> _launchProbe() => _guard(() async {
        final result = await _client.launchProbe(0);
        _toast(result['ok'] == true ? 'slot 0 woken' : 'launch refused: ${result['error']}');
      });

  Future<void> _stop(int slot) => _guard(() async {
        final result = await _client.stop(slot);
        _toast(result['ok'] == true ? 'slot $slot stopped' : 'stop failed: ${result['error']}');
        await _refresh();
      });

  Future<void> _translate() async {
    // Use the native FFI layer to translate the guest path.
    final translated = vcore.translatePath(_probe);
    _toast(translated);
  }

  @override
  Widget build(BuildContext context) {
    final status = _status;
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
          IconButton(onPressed: _refresh, icon: const Icon(Icons.refresh)),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (_error != null)
            Card(
              color: Theme.of(context).colorScheme.errorContainer,
              child: Padding(padding: const EdgeInsets.all(12), child: Text(_error!)),
            ),
          if (status != null) ...[
            _KeyValueCard(rows: {
              'role': status.role,
              'process': status.process,
              'contract': 'v${status.version}',
              'slots': '${status.busy}/${status.slots} busy',
              'native': status.native ? 'loaded' : 'missing',
              'hook': status.hook ? 'instrumented' : 'not installed',
              'io rules': '${status.rules}',
              'apps': '${status.installed}',
            }),
            const SizedBox(height: 16),
            Text('Services', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final service in status.services)
                  Chip(label: Text(service), visualDensity: VisualDensity.compact),
              ],
            ),
          ],
          const SizedBox(height: 24),
          Text('Installed apps', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          Row(
            children: [
              Expanded(
                child: TextField(
                  decoration: const InputDecoration(
                    border: OutlineInputBorder(),
                    labelText: 'device package to import',
                    isDense: true,
                  ),
                  onChanged: (value) => _importPackage = value.trim(),
                  controller: TextEditingController(text: _importPackage),
                ),
              ),
              const SizedBox(width: 8),
              FilledButton(
                onPressed: _busy ? null : _import,
                child: const Text('Import'),
              ),
            ],
          ),
          if (_apps.isEmpty)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 8),
              child: Text('nothing installed yet'),
            ),
          for (final app in _apps)
            ListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              title: Text(app.label),
              subtitle: Text('${app.packageName} · v${app.version} · ${app.activities} activities'),
              trailing: FilledButton.tonal(
                onPressed: _busy ? null : () => _launch(app),
                child: const Text('Launch'),
              ),
            ),
          const SizedBox(height: 24),
          Text('Slots', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          for (final slot in _slots)
            ListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              title: Text('slot ${slot['id']}'),
              subtitle: Text(
                slot['free'] == true
                    ? 'free'
                    : '${slot['package']} (gen ${slot['generation']})',
              ),
              trailing: FilledButton.tonal(
                onPressed: _busy || slot['free'] == true ? null : () => _stop(slot['id'] as int),
                child: const Text('Stop'),
              ),
            ),
          if (_slots.isEmpty)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 8),
              child: Text('slot manager unreachable'),
            ),
          const SizedBox(height: 24),
          Text('Policy probe', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          TextField(
            controller: TextEditingController(text: _probe),
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              labelText: 'guest path',
            ),
            onChanged: (value) => _probe = value,
          ),
          const SizedBox(height: 8),
          FilledButton(onPressed: _translate, child: const Text('Translate')),
          const SizedBox(height: 24),
          Text('Log', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: Theme.of(context).colorScheme.surfaceContainerHighest,
              borderRadius: BorderRadius.circular(12),
            ),
            child: SelectableText(
              _logs.isEmpty ? '(no entries yet)' : _logs.join('\n'),
              style: const TextStyle(fontFamily: 'monospace', fontSize: 11, height: 1.35),
            ),
          ),
          const SizedBox(height: 24),
          Text('B2 probe', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          FilledButton.tonal(
            onPressed: _busy ? null : _launchProbe,
            child: const Text('Launch guest probe in slot 0'),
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
                  children: [
                    SizedBox(
                      width: 96,
                      child: Text(entry.key, style: Theme.of(context).textTheme.labelMedium),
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
