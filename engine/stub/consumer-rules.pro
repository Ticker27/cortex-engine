# Engine stubs are referenced from the merged manifest by class name, so R8 must
# not rename or strip them.
-keep class com.snake.engine.stub.** { *; }
-keep class com.snake.engine.core.Engine { *; }
-keep class com.snake.engine.core.Native { *; }
-keepclasseswithmembernames class * { native <methods>; }
