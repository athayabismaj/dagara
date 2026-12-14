# R8 / ProGuard configuration for Dagara release builds

# Preserve line numbers, source file attribute, generic signatures, and annotations for stacktraces & serialization.
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod,Exceptions
-renamesourcefileattribute SourceFile

# Strip verbose and debug logs in release bytecode.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static boolean isLoggable(java.lang.String, int);
}

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class id.dagara.app.**$$serializer { *; }
-keepclassmembers class id.dagara.app.** {
    *** Companion;
}
-keepclasseswithmembers class id.dagara.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class id.dagara.app.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep class id.dagara.app.data.remote.dto.** { *; }
-keep class id.dagara.app.data.model.** { *; }
-keep class id.dagara.app.data.sync.** { *; }
-keep class id.dagara.app.data.auth.** { *; }

# Retrofit & OkHttp
-keep interface id.dagara.app.data.remote.v1.** { *; }
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.Platform
-dontwarn retrofit2.KotlinExtensions
-dontwarn okhttp3.**
-dontwarn okio.**

# Room database, DAOs, entities, converters, and generated *_Impl classes
-keep @androidx.room.Database class id.dagara.app.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.RoomDatabase$Callback { *; }
-keep class id.dagara.app.data.local.database.*_Impl { *; }
-keep @androidx.room.Dao interface id.dagara.app.** { *; }
-keep @androidx.room.Entity class id.dagara.app.** { *; }
-keepclassmembers class id.dagara.app.data.local.database.LocalConverters {
    @androidx.room.TypeConverter <methods>;
}

# WorkManager workers instantiated via reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ZXing (QRIS QR code & Code128 price tag barcode generation)
-keep class com.google.zxing.** { *; }

# Thermal printer drivers (Bluetooth SPP & USB OTG) and Android PrintDocumentAdapter subclasses
-keep class id.dagara.app.data.printer.** { *; }
-keep class * extends android.print.PrintDocumentAdapter { *; }

# Sentry crash reporting & ANR detection
-keep class io.sentry.** { *; }
-dontwarn io.sentry.**
-keep class id.dagara.app.data.telemetry.** { *; }
