import 'dart:ffi';
import 'dart:io';

/// Platform-specific library name.
static const String _libraryName = 'cortex';

// Generic pointer size and opaque handles.
final class _VoidP extends Pointer<Void> {}
final class _Int8 Ptr extends Pointer<Int8> {}
final class _Int32 Ptr extends Pointer<Int32> {}
final class _Int64 Ptr extends Pointer<Int64> {}
final class _Utf8 Ptr extends Pointer<Utf8> {}

// ---------------------------------------------------------------------------
// Exported C ABI functions from libcortex.so
// ---------------------------------------------------------------------------

/// Add a I/O redirection rule.
/// * from – real path (host filesystem)
/// * to   – virtual path (guest sees this)
/// * uid  – UID ( -1 = all )
/// * flags – rule flags (kRecursive = 1 << 0, kDeny = 1 << 1)
final nativeRule = NativeFunction<NativeFunction<
    void Function(Pointer<Utf8>, Pointer<Utf8>, Int32, Int32)>>(
    lookup<Function>('vcore_add_io_rule'),

/// Translate a guest path using the rule table.
/// Returns a newly allocated UTF‑8 string; the caller must free it with free().
final nativeTranslate = NativeFunction<NativeFunction<
    Pointer<Utf8> Function(Pointer<Utf8>)>>(
    lookup<Function>('vcore_translate_path'),

/// Rule count.
final nativeRuleCount = NativeFunction<NativeFunction<Int32 Function()>>>(
    lookup<Function>('vcore_io_rule_count'),

/// Clear all rules.
final nativeClearRules = NativeFunction<NativeFunction<Void Function()>>>(
    lookup<Function>('vcore_clear_io_rules'),

/// Install syscall hooks (openat, open, faccessat, mkdirat, statx).
/// Returns true if at least one hook was patched.
final nativeInstallHooks = NativeFunction<NativeFunction<Bool Function()>>>(
    lookup<Function>('vcore_install_syscall_hooks'),

/// Initialize the native layer (called once at app start, e.g. from JNI_OnLoad).
/// In a pure‑Dart setup you would call this after the library is loaded.
/// It currently just logs; real init is done on the C++ side.
final nativeInit = NativeFunction<NativeFunction<Void Function(Int32)>>>(
    lookup<Function>('vcore_init'),

// ---------------------------------------------------------------------------
// Helper utilities
// ---------------------------------------------------------------------------

/// Load the native library and bind the ABI functions.
/// Must be called once before using any of the other functions.
DynamicLibrary loadCortexLibrary() {
  // On Android the library is extracted to /data/app/.../lib/cortex.so.
  // Dart's DynamicLibrary.open expects the library to be on the native library path.
  final lib = DynamicLibrary.open(_libraryName);
  return lib;
}

/// Translate a guest path and return the virtual path, or the original if no rule matches.
String translatePath(String path, {bool requireRule = false}) {
  final lib = loadCortexLibrary();
  final fn = nativeTranslate.asFunction<Pointer<Utf8> Function(Pointer<Utf8>)>();
  final input = Utf8Pointer.fromString(path);
  final resultPtr = fn(input);
  if (resultPtr == nullptr) {
    return path; // no rule matched
  }
  final result = resultPtr.toDartString();
  // The C side allocated the string with malloc; free it.
  free(Ptr.fromAddress(reinterpretation<int>(resultPtr)));
  return result;
}

/// [installHooks] attempts to install the low‑level syscall hooks.
bool installHooks() {
  final lib = loadCortexLibrary();
  final fn = nativeInstallHooks.asFunction<Bool Function()>();
  return fn();
}

/// [ruleCount] returns the number of I/O rules currently installed.
int ruleCount() {
  final lib = loadCortexLibrary();
  final fn = nativeRuleCount.asFunction<Int32 Function()>();
  return fn();
}

/// [clearRules] removes all previously added rules.
void clearRules() {
  final lib = loadCortexLibrary();
  final fn = nativeClearRules.asFunction<Void Function()>();
  fn();
}

/// [addRule] adds a single I/O redirection rule.
void addRule(String from, String to, {int uid = -1, int flags = 0}) {
  final lib = loadCortexLibrary();
  final fn = nativeRule.asFunction<
      void Function(Pointer<Utf8>, Pointer<Utf8>, Int32, Int32)>();
  final fromPtr = Utf8Pointer.fromString(from);
  final toPtr = Utf8Pointer.fromString(to);
  fn(fromPtr, toPtr, Int32(uid), Int32(flags));
}
