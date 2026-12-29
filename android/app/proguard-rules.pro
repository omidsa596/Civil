-keepattributes *Annotation*
-keepclassmembers class com.omidsa596.civilledger.data.local.** { *; }
-keepclassmembers class com.omidsa596.civilledger.domain.** { *; }

# Google ML Kit On-Device Text Recognition (bundled) + native bindings
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.libraries.vision.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.libraries.vision.**
-dontwarn okhttp3.**
