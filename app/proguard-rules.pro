# FaceFlow R8 / ProGuard rules.
#
# The release build uses R8 with resource shrinking. MediaPipe, CameraX and
# Kotlin Coroutines all contain reflection, ServiceLoader entries or JNI hooks
# that R8 cannot see statically, so keep those surfaces intact.

# Preserve annotations and generic signatures used by reflection/serialisation.
-keepattributes *Annotation*,InnerClasses,EnclosingMethod,Signature,Exceptions

# Kotlin runtime metadata (needed by reflection and coroutine bridges).
-keep class kotlin.Metadata { *; }
-keep class kotlin.coroutines.Continuation { *; }

# -----------------------------------------------------------------------------
# MediaPipe Tasks Vision (FaceLandmarker) and its native/protobuf dependencies.
# -----------------------------------------------------------------------------
-keep class com.google.mediapipe.** { *; }
-keep interface com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep interface com.google.protobuf.** { *; }

# JNI entry points must keep their original names.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Keep the face-landmarker result types that are constructed from native code.
-keep class com.google.mediapipe.tasks.vision.facelandmarker.** { *; }
-keep class com.google.mediapipe.tasks.vision.core.** { *; }
-keep class com.google.mediapipe.framework.image.** { *; }

-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.auto.value.**

# -----------------------------------------------------------------------------
# CameraX. Keep camera providers/use cases and their generated metadata.
# -----------------------------------------------------------------------------
-keep class androidx.camera.** { *; }
-keep interface androidx.camera.** { *; }
-keepclassmembers class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# -----------------------------------------------------------------------------
# Kotlin Coroutines. Dispatchers and MainDispatcherFactory are loaded reflectively.
# -----------------------------------------------------------------------------
-keep class kotlinx.coroutines.** { *; }
-keep interface kotlinx.coroutines.** { *; }
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# -----------------------------------------------------------------------------
# FaceFlow entry points referenced only from the Android manifest.
# -----------------------------------------------------------------------------
-keep class com.example.faceflow.service.FaceControlService { *; }
-keep class com.example.faceflow.MainActivity { *; }
