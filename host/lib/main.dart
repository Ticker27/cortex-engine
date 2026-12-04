import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Thin UI over the engine. Every call crosses the platform channel once and
/// returns plain data; the engine never calls back into Dart while a guest app
/// is running, so this page cannot be starved by guest code.
void main() => runApp(const SnakeApp());

class SnakeApp extends StatelessWidget {
  const SnakeApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Snake Engine',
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
      );
}

class EngineClient {
  static const _channel = MethodChannel('snake/engine');

  Future<EngineStatus> status() async {
    final result = await _channel.invokeMethod<Map<Object?, Object?>>('status');
    return EngineStatus.fromMap(result ?? const {});
  }

  Future<String> translate(String path) async {
    final result = await _channel.invokeMethod<String>('translate', {'path': path});
    return result ?? path;
  }

  Future<bool> launchProbe(int slot) async {
    final result = await _channel.invokeMethod<bool>('launchProbe', {'slot': slot});
    return result ?? false;
  }
}

class DashboardPage extends StatefulWidget {
  const DashboardPage({super.key});

  @override
  State<DashboardPage> createState() => _DashboardPageState();
}

class _DashboardPageState extends State<DashboardPage> {
  final EngineClient _client = EngineClient();
  EngineStatus? _status;
  String? _error;
  String _probe = '/data/data/com.example.guest/files/db.sqlite';

  @override
  void initState() {
    super.initState();
    _refresh();
  }

  Future<void> _refresh() async {
    try {
      final status = await _client.status();
      if (!mounted) return;
      setState(() {
        _status = status;
        _error = null;
      });
    } on PlatformException catch (e) {
      if (!mounted) return;
      setState(() => _error = '${e.code}: ${e.message}');
    }
  }

  Future<void> _launchProbe() async {
    final started = await _client.launchProbe(0);
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(started ? 'slot 0 woken' : 'launch refused')),
    );
  }

  Future<void> _translate() async {
    final translated = await _client.translate(_probe);
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(translated)),
    );
  }

  @override
  Widget build(BuildContext context) {
    final status = _status;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Snake Engine'),
        actions: [
          IconButton(onPressed: _refresh, icon: const Icon(Icons.refresh)),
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
          if (status != null) ...[
            _KeyValueCard(rows: {
              'role': status.role,
              'process': status.process,
              'contract': 'v${status.version}',
              'slots': '${status.busy}/${status.slots} busy',
              'native': status.native ? 'loaded' : 'missing',
              'hook': status.hook ? 'instrumented' : 'not installed',
              'io rules': '${status.rules}',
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
            Text('B2 probe', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 8),
            FilledButton.tonal(
              onPressed: _launchProbe,
              child: const Text('Launch guest probe in slot 0'),
            ),
          ],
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
