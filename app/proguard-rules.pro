# VidMax R8 rules — release minification + resource shrinking

# Reproducible stack traces with line numbers for crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# ── NewPipe Extractor (YouTube / online music) ───────────────────────────────
-keep class org.schabi.newpipe.** { *; }
-dontwarn org.schabi.newpipe.**
-dontwarn org.mozilla.**
-dontwarn org.jsoup.**

# ── SMB (smbj + bouncycastle) ────────────────────────────────────────────────
-keep class com.hierynomus.** { *; }
-dontwarn com.hierynomus.**
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**

# ── MBassador event bus (SMBJ runtime dependency, reflection-driven) ──────────
# SMBJ subscribes its Connection/Session/SMBClient listeners through MBassador.
# SubscriptionFactory instantiates the handler invocation reflectively via
# getConstructor(SubscriptionContext), so R8 must keep these classes and their
# constructors. Without this, release builds fail every SMB connect with:
# "The provided handler invocation did not specify the necessary constructor".
-keep class net.engio.mbassy.** { *; }
-keepclassmembers class * {
    @net.engio.mbassy.listener.Handler *;
}
-dontwarn net.engio.mbassy.**

# ── WebDAV (sardine-android uses Simple XML reflection serializer) ───────────
-keep class com.thegrizzlylabs.sardineandroid.** { *; }
-keep class org.simpleframework.xml.** { *; }
-keepclassmembers class com.thegrizzlylabs.sardineandroid.model.** { *; }
-dontwarn com.thegrizzlylabs.sardineandroid.**
-dontwarn org.simpleframework.xml.**
-dontwarn javax.xml.**
-dontwarn org.xmlpull.**
-dontwarn org.codehaus.**
-dontwarn xpp3.**

# ── OkHttp / OkHttp logging interceptor ──────────────────────────────────────
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# ── Glide (compose beta) ─────────────────────────────────────────────────────
-keep public class * extends com.bumptech.glide.module.AppGlideModule
-keep class com.bumptech.glide.** { *; }
-dontwarn com.bumptech.glide.**

# ── NanoHttpd (local streaming proxy) ────────────────────────────────────────
-keep class fi.iki.elonen.** { *; }
-dontwarn fi.iki.elonen.**

# ── MPV native bridge (JNI, package is.xyz.mpv) ──────────────────────────────
-keep class is.xyz.mpv.** { *; }
-keepclassmembers class is.xyz.mpv.MPVLib {
    native <methods>;
}

# ── Catch-all for optional/compile-only references in bundled libraries ──────
# R8 still shrinks code; this only suppresses missing-class diagnostics for
# classes that never exist on Android (javax.*, java.lang.management, etc).
-dontwarn **

# ── App enums persisted via valueOf() in SharedPreferences ───────────────────
-keepclassmembers enum com.vidmax.player.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ── jump3r (pure-Java LAME MP3 encoder) & ZXing QR core ──────────────────
-dontwarn de.sciss.jump3r.**
-dontwarn javax.sound.**
-dontwarn com.google.zxing.**

# ── Services / activities reached from the Manifest are kept by AGP rules ────
