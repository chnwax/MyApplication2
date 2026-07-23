# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep FFmpeg audio renderer — ExoPlayer discovers it via reflection.
# Without this, release builds strip the class and E-AC3 decoding silently fails.
-keep class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer { *; }
-keep class org.jellyfin.** { *; }

# Room / WorkManager generated *_Impl databases are created via reflection.
# R8 full-mode strips their no-arg constructor → NoSuchMethodException
# (androidx.work.impl.WorkDatabase_Impl.<init>) crash at startup.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }

# kotlinx.serialization — keep generated serializers for @Serializable classes
# (type-safe nav routes in NavRoutes.kt + JSON prefs in SettingsStore.kt).
# Without these, route/JSON serializer lookup fails at runtime.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class com.example.myapplication.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.myapplication.**$$serializer { *; }

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile