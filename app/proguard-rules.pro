# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.callme.app.network.**$$serializer { *; }
-keepclassmembers class com.callme.app.network.** {
    *** Companion;
}
-keepclasseswithmembers class com.callme.app.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}
