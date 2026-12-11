# Minification is off; these rules only matter if it is switched on.
# JNI entry points and the callback object used from native code.
-keep class app.transcriber.WhisperLib { *; }
-keep class app.transcriber.WhisperLib$Companion { *; }
-keep class app.transcriber.ProgressBridge { *; }
