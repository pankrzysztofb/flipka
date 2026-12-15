# Keep Kotlinx Serialization generated serializers and model classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class pl.pankrzysztofb.flipka.data.model.**$$serializer { *; }
-keepclassmembers class pl.pankrzysztofb.flipka.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class pl.pankrzysztofb.flipka.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
