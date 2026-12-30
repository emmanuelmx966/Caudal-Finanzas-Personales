# Caudal ProGuard / R8 hardening rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Firestore data models annotated with @Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.** {
    public <init>();
    <fields>;
}

# Keep Biometric API classes
-keep class androidx.biometric.** { *; }

# Keep Firebase & Google Credential classes
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
