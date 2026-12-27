import 'package:flutter/material.dart';

import 'features/engine/engine_screen.dart';

void main() => runApp(const VortexionApp());

class VortexionApp extends StatelessWidget {
  const VortexionApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'VORTEXION',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF5B5BD6)),
        useMaterial3: true,
      ),
      home: const EngineScreen(),
    );
  }
}
