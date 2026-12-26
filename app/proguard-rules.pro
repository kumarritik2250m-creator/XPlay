# ProGuard rules for XPlay
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class androidx.media3.decoder.ffmpeg.** { *; }
