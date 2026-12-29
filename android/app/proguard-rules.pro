-keepattributes *Annotation*
-keepclassmembers class com.omidsa596.civilledger.data.local.** { *; }
-keepclassmembers class com.omidsa596.civilledger.domain.** { *; }

# Tesseract4Android / Leptonica JNI Keep Rules (offline Persian + English OCR)
-keep class com.googlecode.tesseract.android.** { *; }
-keepclassmembers class com.googlecode.tesseract.android.** {
    native <methods>;
    *int *;
}
-keep class com.googlecode.leptonica.android.** { *; }
-keepclassmembers class com.googlecode.leptonica.android.** {
    native <methods>;
    *int *;
}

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
-dontwarn com.googlecode.tesseract.**
-dontwarn com.googlecode.leptonica.**
-dontwarn okhttp3.**
