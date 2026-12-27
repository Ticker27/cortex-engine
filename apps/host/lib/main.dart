import 'package:flutter/material.dart';

import 'features/engine/engine_screen.dart';

void main() => runApp(const CortexEngineApp());

class CortexEngineApp extends StatelessWidget {
  const CortexEngineApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Cortex Engine',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF5B5BD6)),
        useMaterial3: true,
      ),
      home: const EngineScreen(),
    );
  }
}
