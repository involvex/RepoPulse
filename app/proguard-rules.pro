# RepoPulse R8 keep rules for the minified release build.
# Library consumer rules already ship with Retrofit, Moshi, Room, WorkManager,
# Glance, and kotlinx.serialization. These rules cover reflection the app uses
# on top of those libraries.

# Crash reports and the CI mapping artifact need file/line numbers.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Retrofit reads service annotations and generic return types at runtime.
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Moshi codegen adapters plus the KotlinJsonAdapterFactory fallback in
# ApiClientFactory, which reflects Kotlin property names.
-keep class kotlin.Metadata { *; }
-keep class com.squareup.moshi.** { *; }
-keepclassmembers class ** {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keep @com.squareup.moshi.JsonQualifier interface *
-keepnames @com.squareup.moshi.JsonClass class *
-keep class **JsonAdapter {
    <init>(...);
    <fields>;
}
-keep class dev.involvex.data.remote.** { *; }
-keepclassmembers class dev.involvex.data.remote.** { *; }

# WorkManager constructs CoroutineWorkers by class name.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class dev.involvex.work.SyncWorker { *; }

# Glance widget receivers are declared in the manifest.
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class dev.involvex.widget.** { *; }

# Type-safe Compose Navigation routes serialized in MainActivity.
-keepattributes *Annotation*
-keep,includedescriptorclasses class dev.involvex.**$$serializer { *; }
-keepclassmembers class dev.involvex.** {
    *** Companion;
}
-keepclasseswithmembers class dev.involvex.** {
    kotlinx.serialization.KSerializer serializer(...);
}
