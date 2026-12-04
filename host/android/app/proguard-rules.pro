# Engine stubs are resolved from the merged manifest by name.
-keep class com.cortex.engine.stub.** { *; }
-keep class com.cortex.engine.core.Engine { *; }
-keep class com.cortex.engine.core.Native { *; }
-keep class com.cortex.engine.core.ClientConfig { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Flutter keeps its own rules; nothing to add here.
