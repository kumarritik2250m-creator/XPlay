# ProGuard / R8 rules for XPlay Release builds

# Preserve reflection, generics, annotations, and readable crash stack traces
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
    @androidx.annotation.Keep <fields>;
}

# youtubedl-android (yt-dlp + ffmpeg) & transitive Jackson JSON parsing
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.yausername.**
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**

# Room Database, Entities, DAOs, generated _Impl classes & XPlay data models
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.xplay.media.** { *; }
-keep @androidx.room.Dao interface com.xplay.media.** { *; }
-keep class com.xplay.media.data.db.** { *; }
-keep class com.xplay.media.data.model.** { *; }
-keep class **_Impl { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-dontwarn androidx.room.paging.**

# AndroidX Media3 / ExoPlayer, Jellyfin FFmpeg audio decoder & custom SMB/stream classes
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class androidx.media3.exoplayer.ffmpeg.** { *; }
-keep class androidx.media3.decoder.** { *; }
-keep class * implements androidx.media3.datasource.DataSource { *; }
-keep class com.xplay.media.network.SmbDataSourceFactory { *; }
-keep class com.xplay.media.network.PlayableStreamResult { *; }
-keep class com.xplay.media.network.RemoteStreamRegistry { *; }
-dontwarn androidx.media3.**

# Coil & video frame decoder (plus transitive OkHttp/Okio)
-keep class coil.** { *; }
-dontwarn coil.**
-dontwarn okhttp3.**
-dontwarn okio.**

# SMBJ (Local Network SMB/LAN) & transitive crypto/logging optional classes
-keep class com.hierynomus.** { *; }
-dontwarn com.hierynomus.**
-dontwarn org.bouncycastle.**
-dontwarn org.slf4j.**
-dontwarn net.engio.mbassy.**
-dontwarn javax.naming.**
-dontwarn org.ietf.jgss.**

# Coroutines, Biometric & ZXing QR code
-dontwarn kotlinx.coroutines.**
-dontwarn androidx.biometric.**
-dontwarn com.google.zxing.**
-dontwarn javax.el.**
