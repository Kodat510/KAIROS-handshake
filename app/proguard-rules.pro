# kotlinx-serialization, Room, Nearby, CameraX and ZXing ship their own consumer rules.

# sherpa-onnx (M2): the native side reads Kotlin config classes by field name over JNI.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# LiteRT-LM (M3): JNI bindings, plus tool classes read by reflection (@Tool, @ToolParam).
-keep class com.google.ai.edge.litertlm.** { *; }
-keepclassmembers class * {
    @com.google.ai.edge.litertlm.Tool *;
}
# Our tool set is read with Kotlin reflection: keep its names, parameter names and annotations.
-keep class com.kairos.handshake.extract.DealTools { *; }
-keep class kotlin.Metadata { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault,Signature

# MediaPipe and ML Kit (M6 photo labeling): native graph and model classes looked up by name.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.mlkit.**
