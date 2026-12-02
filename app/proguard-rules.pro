-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt

# Kotlinx Serialization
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

# Jetpack Glance & WorkManager reflection-instantiated classes
-keep class com.garminwidget.widget.GarminDashboardWidget { *; }
-keep class com.garminwidget.widget.GarminWidgetReceiver { *; }
-keep class com.garminwidget.widget.RefreshWidgetAction { *; }
-keep class com.garminwidget.worker.GarminSyncWorker { *; }
