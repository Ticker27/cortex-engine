import 'dart:convert';
import 'dart:ffi';

import 'package:ffi/ffi.dart';

/// Android shared-library filename produced by the CMake `cortex` target.
const String _libraryName = 'libcortex.so';

// ---------------------------------------------------------------------------
// Exported C ABI functions from libcortex.so
// ---------------------------------------------------------------------------

// Native signatures use dart:ffi marker types. Dart signatures use the types
// that callers actually receive: int for C integers, bool for C bool, and void
// for C void.
typedef _AddRuleNative = Void Function(
    Pointer<Uint8>, Pointer<Uint8>, Int32, Int32);
typedef _AddRuleDart =
    void Function(Pointer<Uint8>, Pointer<Uint8>, int, int);

typedef _TranslateNative = Pointer<Uint8> Function(Pointer<Uint8>);
typedef _TranslateDart = Pointer<Uint8> Function(Pointer<Uint8>);

typedef _RuleCountNative = Int32 Function();
typedef _RuleCountDart = int Function();

typedef _ClearRulesNative = Void Function();
typedef _ClearRulesDart = void Function();

typedef _InstallHooksNative = Bool Function();
typedef _InstallHooksDart = bool Function();

typedef _HookCountNative = Int32 Function();
typedef _HookCountDart = int Function();

typedef _IsManagedNative = Bool Function(Pointer<Uint8>);
typedef _IsManagedDart = bool Function(Pointer<Uint8>);

/// The loaded [DynamicLibrary]. Bindings are lazy so importing this file never
/// touches the native library before the app is ready.
DynamicLibrary? _lib;

/// Load the native library. Must be called before any binding is used.
DynamicLibrary loadCortexLibrary() {
  return _lib ??= DynamicLibrary.open(_libraryName);
}

final _AddRuleDart _addRule = loadCortexLibrary()
    .lookupFunction<_AddRuleNative, _AddRuleDart>('vcore_add_io_rule');
final _TranslateDart _translate = loadCortexLibrary()
    .lookupFunction<_TranslateNative, _TranslateDart>('vcore_translate_path');
final _RuleCountDart _ruleCount = loadCortexLibrary()
    .lookupFunction<_RuleCountNative, _RuleCountDart>('vcore_io_rule_count');
final _ClearRulesDart _clearRules = loadCortexLibrary()
    .lookupFunction<_ClearRulesNative, _ClearRulesDart>('vcore_clear_io_rules');
final _InstallHooksDart _installHooks = loadCortexLibrary()
    .lookupFunction<_InstallHooksNative, _InstallHooksDart>(
        'vcore_install_syscall_hooks');
final _HookCountDart _hookCount = loadCortexLibrary()
    .lookupFunction<_HookCountNative, _HookCountDart>('vcore_hook_count');
final _IsManagedDart _isManaged = loadCortexLibrary()
    .lookupFunction<_IsManagedNative, _IsManagedDart>('vcore_is_managed_path');

// ---------------------------------------------------------------------------
// Helper utilities
// ---------------------------------------------------------------------------

/// Encode a Dart string as a NUL-terminated UTF-8 C string in a
/// `malloc`-allocated buffer. The caller must [freeCString] it.
Pointer<Uint8> toCString(String value) {
  final bytes = utf8.encode(value);
  final buffer = malloc<Uint8>(bytes.length + 1);
  for (var i = 0; i < bytes.length; i++) {
    buffer[i] = bytes[i];
  }
  buffer[bytes.length] = 0;
  return buffer;
}

/// Free a buffer produced by [toCString] or returned by the C ABI.
void freeCString(Pointer<Uint8> buffer) {
  malloc.free(buffer);
}

/// Read a NUL-terminated UTF-8 C string into a Dart string.
String fromCString(Pointer<Uint8> pointer) {
  final bytes = <int>[];
  for (var i = 0; pointer[i] != 0; i++) {
    bytes.add(pointer[i]);
  }
  return utf8.decode(bytes);
}

/// Translate a guest path and return the virtual path, or the original path if
/// no rule matches. Every native allocation is released on all return paths.
String translatePath(String path, {bool requireRule = false}) {
  final input = toCString(path);
  try {
    final result = _translate(input);
    if (result == nullptr) return path;
    try {
      return fromCString(result);
    } finally {
      freeCString(result);
    }
  } finally {
    freeCString(input);
  }
}

/// Attempt to install the low-level syscall hooks.
bool installHooks() => _installHooks();

/// Return the number of I/O rules currently installed.
int ruleCount() => _ruleCount();

/// Remove all previously added rules.
void clearRules() => _clearRules();

/// Add a single I/O redirection rule.
void addRule(String from, String to, {int uid = -1, int flags = 0}) {
  final fromPointer = toCString(from);
  try {
    final toPointer = toCString(to);
    try {
      _addRule(fromPointer, toPointer, uid, flags);
    } finally {
      freeCString(toPointer);
    }
  } finally {
    freeCString(fromPointer);
  }
}

/// Number of syscall hooks currently patched into libc.
int hookCount() => _hookCount();

/// True when [path] is covered by a non-deny rule (belongs to the sandbox).
bool isManagedPath(String path) {
  final pointer = toCString(path);
  try {
    return _isManaged(pointer);
  } finally {
    freeCString(pointer);
  }
}
