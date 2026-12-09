# Preserve line numbers and debug metadata for crash stack traces
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Kotlin metadata & serialization basics
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.reflect.**

# SONARA models, remote DTOs, repository state, and updater DTOs (Moshi + InnerTube/Piped/Invidious/Audius)
-keep class com.example.model.** { *; }
-keep class com.example.data.remote.** { *; }
-keep class com.example.data.repository.** { *; }
-keep class com.example.updater.** { *; }

# Moshi & KSP generated JsonAdapter classes
-keep class com.squareup.moshi.** { *; }
-keep class * extends com.squareup.moshi.JsonAdapter { *; }
-keepclasseswithmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keepclasseswithmembers class * {
    @com.squareup.moshi.JsonClass <fields>;
}
-keepclasseswithmembers class *JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-dontwarn com.squareup.moshi.**

# Retrofit 2
-keepattributes Exceptions
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}
-keep interface com.example.data.remote.** { *; }
-dontwarn retrofit2.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# OkHttp 3 & Okio
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Room Database entities, DAOs, and generated implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.local.** { *; }
-dontwarn androidx.room.**

# WorkManager
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.data.download.** { *; }

# Media3 / ExoPlayer (Progressive + HLS + DataSource + PlaybackService)
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-keep class com.example.player.** { *; }
-dontwarn androidx.media3.**

# Kotlinx Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
