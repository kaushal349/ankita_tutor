# PrepBoard Release R8 / ProGuard Rules
-keepattributes JavascriptInterface,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# Keep WebView JS Bridge methods so R8 never strips or renames them in release builds
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.ankitatutor.android.MainActivity$PrepBoardAndroidBridge { *; }

# Keep kotlinx.serialization models & companions
-keepattributes *Annotation*, InnerClasses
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
