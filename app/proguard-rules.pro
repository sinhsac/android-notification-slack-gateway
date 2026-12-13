# GNG – keep what reflection / Room / WorkManager need; strip the rest in release.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# WorkManager
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.ListenableWorker
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}

# OkHttp / platform
-dontwarn okhttp3.internal.platform.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Keep our data models used across process boundaries / serialization boundaries
-keep class com.gng.gateway.domain.model.** { *; }
-keep class com.gng.gateway.data.local.NotificationEventEntity { *; }

# Application entry
-keep class com.gng.gateway.GngApp { *; }
-keep class com.gng.gateway.notification.NotificationListener { *; }

# Keep-alive FGS + boot
-keep class com.gng.gateway.worker.KeepAliveService { *; }
-keep class com.gng.gateway.worker.BootReceiver { *; }
