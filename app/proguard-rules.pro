# ==============================================================================
# Caudal ProGuard / R8 Production Hardening Rules (EPIC-001 T1.6)
# Package: com.caudal.emmanuelmx
# ==============================================================================

# Preserve annotations, generics, signatures, and enclosing metadata required by
# Firestore reflection, Hilt/Dagger, and Kotlin coroutines.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firestore & domain data models (reflection deserialization safety)
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.caudal.emmanuelmx.data.** {
    public <init>(...);
    <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.IgnoreExtraProperties *;
}
-keep class com.caudal.emmanuelmx.data.UserProfile { *; }
-keep class com.caudal.emmanuelmx.data.Account { *; }
-keep class com.caudal.emmanuelmx.data.TransactionRecord { *; }
-keep class com.caudal.emmanuelmx.data.Budget { *; }
-keep class com.caudal.emmanuelmx.data.SavingsGoal { *; }
-keep class com.caudal.emmanuelmx.data.Debt { *; }
-keep class com.caudal.emmanuelmx.data.RecurringBill { *; }
-keep class com.caudal.emmanuelmx.data.CustomCategory { *; }
-keep class com.caudal.emmanuelmx.data.LocalSecuritySettings { *; }

# Keep enums used in Firestore string mapping and serialization
-keepclassmembers enum com.caudal.emmanuelmx.data.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Hilt / Dagger generated components
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-dontwarn dagger.hilt.**
-dontwarn javax.annotation.**

# Firebase Auth, Firestore & Google Credential Manager
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn androidx.credentials.**

# BiometricPrompt API
-keep class androidx.biometric.** { *; }

# Keep domain models & DTOs referenced by reflection or serialized cleanly
-keep @androidx.annotation.Keep class com.caudal.emmanuelmx.domain.** { *; }

# WorkManager & Glance AppWidget
-keep class androidx.work.** { *; }
-keep class com.caudal.emmanuelmx.notifications.** { *; }
-keep class androidx.glance.** { *; }
-keep class com.caudal.emmanuelmx.widget.** { *; }
-dontwarn androidx.glance.**

# Vico Charts & OkHttp
-keep class com.patrykandpatrick.vico.** { *; }
-dontwarn com.patrykandpatrick.vico.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Kotlin coroutines & DataStore
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**
-dontwarn com.google.errorprone.annotations.**
