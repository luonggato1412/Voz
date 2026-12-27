# Kotlinx Serialization rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.vozreader.**$$serializer { *; }
-keepclassmembers class com.vozreader.** {
    *** Companion;
}
-keepclasseswithmembers class com.vozreader.** {
    kotlinx.serialization.KSerializer serializer(...);
}
