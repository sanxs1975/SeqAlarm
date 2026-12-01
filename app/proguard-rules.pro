-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.sanx.seqalarm.model.**$$serializer { *; }
-keepclassmembers class com.sanx.seqalarm.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.sanx.seqalarm.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class com.sanx.seqalarm.alarm.** { *; }
-keep class com.sanx.seqalarm.widget.** { *; }
-keep class com.sanx.seqalarm.ui.AlarmAlertActivity { *; }
-keep class com.sanx.seqalarm.ui.MainActivity { *; }
