# Proguard rules for Meo Music Audiophile App
-keep class com.meomusic.app.data.local.entity.** { *; }
-keep class androidx.media3.** { *; }
-keepattributes *Annotation*
-dontwarn androidx.media3.**
