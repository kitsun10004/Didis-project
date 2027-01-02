# Pooks ProGuard / R8 rules
-keepattributes *Annotation*
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.pooks.app.data.repository.SyncBookDto { *; }
-keepclassmembers class com.pooks.app.data.repository.SyncAnnotationDto { *; }
