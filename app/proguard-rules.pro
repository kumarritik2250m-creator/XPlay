# ProGuard rules for XPlay
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
