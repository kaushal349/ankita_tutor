# PrepBoard Pure Native Jetpack Compose Release R8 / ProGuard Rules
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,*Annotation*

# Keep WorkManager custom worker constructor
-keep class com.ankitatutor.android.notifications.StudyReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Suppress optional annotation warnings in R8 full mode (OkHttp / Tink / Guava annotations)
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**

# Keep kotlinx.serialization models & generated serializers
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ankitatutor.android.data.model.**$$serializer { *; }
-keepclassmembers class com.ankitatutor.android.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.ankitatutor.android.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
