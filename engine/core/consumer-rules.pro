# Consumer ProGuard rules for the engine core library.
#
# The engine keeps guest apps working through reflection (mBase swaps,
# ActivityThread instrumentation, PackageManager binder proxies, asset paths).
# Consumer apps (the host) must not strip or rename anything those paths touch.

# Engine's own entry points and the API surface the host calls directly.
-keep class com.cortex.engine.core.Engine { *; }
-keep class com.cortex.engine.core.EngineLog { *; }
-keep class com.cortex.engine.core.Native { *; }

# The wire contract and process roles are read reflectively by stubs.
-keep class com.cortex.engine.api.** { *; }

# Slot control plane: binder transaction codes and payload layouts.
-keep class com.cortex.engine.core.client.** { *; }

# Proxy dispatch: stub components call these by name.
-keep class com.cortex.engine.core.ProxyBridge { *; }
-keep class com.cortex.engine.core.EngineBundles { *; }
-keep class com.cortex.engine.core.ClientConfig { *; }
-keep class com.cortex.engine.core.ClientBinder { *; }

# Guest context/application machinery uses reflection on framework fields.
-keep class com.cortex.engine.core.activity.** { *; }

# Installed-app index and storage layout.
-keep class com.cortex.engine.core.apps.** { *; }
-keep class com.cortex.engine.core.storage.** { *; }

# Parcelable payloads crossing the process boundary.
-keepclassmembers class com.cortex.engine.core.ClientConfig implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Hook handlers are invoked by name from the native layer.
-keep interface com.cortex.engine.api.MethodHandler { *; }
-keep class com.cortex.engine.api.IHookRegistry$RegisteredHook { *; }
