# Engine stubs are referenced from the merged manifest by class name, so R8 must
# not rename or strip them.
-keep class com.cortex.engine.stub.** { *; }
-keep class com.cortex.engine.core.Engine { *; }
-keep class com.cortex.engine.core.Native { *; }
-keepclasseswithmembernames class * { native <methods>; }
