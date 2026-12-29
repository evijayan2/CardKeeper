# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in proguard-android-optimize.txt

-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod

# Bouncy Castle
-dontwarn org.bouncycastle.**

# pdfbox-android optional JPEG2000 filter classes (unused for AES-256 encryption)
-dontwarn com.gemalto.jp2.**

# ML Kit / Firebase ComponentRegistrar classes are instantiated reflectively
# by MlKitComponentDiscoveryService using their no-arg constructor.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}

# ---- kotlinx.serialization (targeted, no blanket keeps) ----
# Keep generated KSerializer implementations (reflection-based lookup by Json).
-keepnames class * implements kotlinx.serialization.KSerializer

# Keep sealed pipeline step hierarchy (classDiscriminator = "op").
-keep class com.impactflowlabs.cardkeeper.pipeline.PipelineStep { *; }
-keepnames class com.impactflowlabs.cardkeeper.pipeline.PipelineStep$* { *; }

# Keep domain/backup/billing serializers.
-keepnames class com.impactflowlabs.cardkeeper.data.model.DocumentRecord { *; }
-keepnames class com.impactflowlabs.cardkeeper.data.backup.BackupEnvelopeHeader { *; }
-keepnames class com.impactflowlabs.cardkeeper.data.backup.BackupV2Payload { *; }
-keepnames class com.impactflowlabs.cardkeeper.billing.CachedEntitlement { *; }
-keepnames class com.impactflowlabs.cardkeeper.billing.EntitlementCache { *; }
-keepnames class com.impactflowlabs.cardkeeper.pack.PackIndex { *; }
-keepnames class com.impactflowlabs.cardkeeper.pack.RegionPackManifest { *; }

# ---- WorkManager (reflective Worker instantiation) ----
-keep class com.impactflowlabs.cardkeeper.worker.ExpirationCheckWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ---- Room (WorkManager transitive room-runtime:2.6.1) ----
# Room 2.6.1 consumer rules omit `<init>()`, which R8 full mode strips,
# causing WorkManagerInitializer to crash with NoSuchMethodException on startup.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}

# ---- kotlinx.coroutines (continuation names) ----
-keepnames class kotlinx.coroutines.** { *; }

# ---- DataStore Preferences (reflective access) ----
-keepnames class androidx.datastore.preferences.core.** { *; }
