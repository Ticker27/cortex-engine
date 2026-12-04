# Engine stubs are resolved from the merged manifest by name.
-keep class com.snake.engine.stub.** { *; }
-keep class com.snake.engine.core.Engine { *; }
-keep class com.snake.engine.core.Native { *; }
-keep class com.snake.engine.core.ClientConfig { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Flutter keeps its own rules; nothing to add here.
