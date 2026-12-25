# Add project specific ProGuard rules here.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tarc1n.fisherman.**$$serializer { *; }
-keepclassmembers class com.tarc1n.fisherman.** {
    *** Companion;
}
-keepclasseswithmembers class com.tarc1n.fisherman.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}

-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
