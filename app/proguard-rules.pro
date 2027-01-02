# ProGuard / R8 rules for XPlay Release builds

# Preserve reflection, generics, annotations, and readable crash stack traces
-keepattributes *Annotation*,Signature,Exceptions,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
    @androidx.annotation.Keep <fields>;
}

# youtubedl-android (yt-dlp + ffmpeg), commons-compress/io zip extraction & Jackson JSON parsing
-keep class com.yausername.** { *; }
-keepclassmembers class com.yausername.** { *; }
-keep class com.xplay.media.network.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keepclassmembers class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepclassmembers class com.fasterxml.jackson.** { *; }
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
-keep class okhttp3.** { *; }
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

# WebView JavaScript bridge (XPlayWebJsBridge)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Offline-first Remote Config models
-keep class com.xplay.media.config.** { *; }

# NewPipeExtractor (native YouTube stream extraction) & transitive Rhino/nanojson/jsoup/protobuf
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class com.grack.nanojson.** { *; }
-keep class org.jsoup.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.xplay.media.hybrid.** { *; }
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.schabi.newpipe.extractor.**
-dontwarn javax.script.**
-dontwarn org.w3c.dom.**

# NewPipeExtractor / Rhino / Jsoup optional JVM & annotation classes
-dontwarn jdk.dynalink.**
-dontwarn org.jspecify.annotations.**
-dontwarn org.mozilla.javascript.**
-dontwarn org.jsoup.**
-keep class org.mozilla.javascript.** { *; }
-keep class org.schabi.newpipe.extractor.** { *; }

# Guard full Media3, NewPipe, Gson & org.json packages against R8 reflection stripping
-keep class androidx.media3.** { *; }
-keep class org.schabi.newpipe.** { *; }
-keep class com.google.gson.** { *; }
-keep class org.json.** { *; }
-dontwarn com.google.gson.**
-dontwarn org.json.**
