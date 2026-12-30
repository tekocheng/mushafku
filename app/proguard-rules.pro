-keepattributes Signature, *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class id.mushafku.data.**$$serializer { *; }
-keepclassmembers class id.mushafku.data.** {
    *** Companion;
}
-keepclasseswithmembers class id.mushafku.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
