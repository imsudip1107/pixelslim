# Preserve generic signatures, annotations, and metadata required by Hilt and Compose
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable

# Keep Hilt generated entry points and ViewModel factories
-keep,allowobfuscation,allowshrinking class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Keep AndroidX ExifInterface reflective constants intact
-keep class androidx.exifinterface.media.ExifInterface { *; }

# Preserve the public clean-room compression engine API
-keep public class dev.cleancompress.** { public protected *; }

# Strip noisy verbose/debug logs in release builds while preserving warnings and errors
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
