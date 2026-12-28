import 'dart:convert';
import 'dart:ffi';
import 'dart:io';

/// Platform-specific library name.
const String _libraryName = 'cortex';

// ---------------------------------------------------------------------------
// Exported C ABI functions from libcortex.so
// ---------------------------------------------------------------------------

/// The loaded [DynamicLibrary]. [loadCortexLibrary] must be called first;
/// binding happens lazily so importing this file never touches the native
/// library before the app is ready.
DynamicLibrary? _lib;

/// Load the native library and bind the ABI functions.
/// Must be called once before using any of the other functions.
DynamicLibrary loadCortexLibrary() {
  _lib ??= DynamicLibrary.open(_libraryName);
  return _lib!;
}

/// Add an I/O redirection rule.
/// * from – real path (host filesystem)
/// * to   – virtual path (guest sees this)
/// * uid  – UID ( -1 = all )
/// * flags – rule flags (kRecursive = 1 << 0, kDeny = 1 << 1)
void Function(Pointer<Uint8>, Pointer<Uint8>, Int32, Int32) _nativeRule() =>
    loadCortexLibrary()
        .lookup<NativeFunction<
            void Function(Pointer<Uint8>, Pointer<Uint8>, Int32, Int32)>>(
            'vcore_add_io_rule')
        .asFunction();

/// Translate a guest path using the rule table.
/// Returns a newly allocated UTF‑8 string; the caller must free it with free().
Pointer<Uint8> Function(Pointer<Uint8>) _nativeTranslate() =>
    loadCortexLibrary()
        .lookup<NativeFunction<Pointer<Uint8> Function(Pointer<Uint8>)>>(
            'vcore_translate_path')
        .asFunction();

/// Rule count.
Int32 Function() _nativeRuleCount() =>
    loadCortexLibrary()
        .lookup<NativeFunction<Int32 Function()>>('vcore_io_rule_count')
        .asFunction();

/// Clear all rules.
void Function() _nativeClearRules() =>
    loadCortexLibrary()
        .lookup<NativeFunction<Void Function()>>('vcore_clear_io_rules')
        .asFunction();

/// Install syscall hooks (openat, open, faccessat, mkdirat, statx).
/// Returns true if at least one hook was patched.
Bool Function() _nativeInstallHooks() =>
    loadCortexLibrary()
        .lookup<NativeFunction<Bool Function()>>('vcore_install_syscall_hooks')
        .asFunction();

/// Initialize the native layer (called once at app start, e.g. from JNI_OnLoad).
/// In a pure‑Dart setup you would call this after the library is loaded.
/// It currently just logs; real init is done on the C++ side.
Void Function(Int32) _nativeInit() =>
    loadCortexLibrary()
        .lookup<NativeFunction<Void Function(Int32)>>('vcore_init')
        .asFunction();

// ---------------------------------------------------------------------------
// Helper utilities
// ---------------------------------------------------------------------------

/// Encode a Dart string as a NUL-terminated UTF‑8 C string in a
/// `malloc`-allocated buffer. The caller must [freeCString] it.
Pointer<Uint8> toCString(String s) {
  final bytes = utf8.encode(s);
  final buf = malloc<Uint8>(bytes.length + 1) as Pointer<Uint8>;
  for (var i = 0; i < bytes.length; i++) {
    buf[i] = bytes[i];
  }
  buf[bytes.length] = 0;
  return buf;
}

/// Free a buffer produced by [toCString].
void freeCString(Pointer<Uint8> buf) {
  free(buf.cast<Void>());
}

/// Read a NUL-terminated UTF‑8 C string into a Dart string.
/// The pointer must be freed by the caller (the C side allocates it with
/// `malloc` and hands ownership to the caller).
String fromCString(Pointer<Uint8> ptr) {
  final bytes = <int>[];
  var i = 0;
  while (true) {
    final b = ptr[i];
    if (b == 0) break;
    bytes.add(b);
    i++;
  }
  return utf8.decode(bytes);
}

/// Translate a guest path and return the virtual path, or the original if no rule matches.
String translatePath(String path, {bool requireRule = false}) {
  final fn = _nativeTranslate();
  final input = toCString(path);
  final resultPtr = fn(input);
  freeCString(input);
  if (resultPtr == nullptr) {
    return path; // no rule matched
  }
  final result = fromCString(resultPtr);
  // The C side allocated the string with malloc; free it.
  freeCString(resultPtr.cast<Uint8>());
  return result;
}

/// [installHooks] attempts to install the low‑level syscall hooks.
bool installHooks() {
  return _nativeInstallHooks()();
}

/// [ruleCount] returns the number of I/O rules currently installed.
int ruleCount() {
  return _nativeRuleCount()();
}

/// [clearRules] removes all previously added rules.
void clearRules() {
  _nativeClearRules()();
}

/// [addRule] adds a single I/O redirection rule.
void addRule(String from, String to, {int uid = -1, int flags = 0}) {
  final fn = _nativeRule();
  final fromPtr = toCString(from);
  final toPtr = toCString(to);
  fn(fromPtr, toPtr, Int32(uid), Int32(flags));
  freeCString(fromPtr);
  freeCString(toPtr);
}
