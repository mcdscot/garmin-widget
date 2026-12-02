-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.garminwidget.data.model.**$$serializer { *; }
-keepclassmembers class com.garminwidget.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.garminwidget.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
