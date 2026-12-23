# Preserve Firestore model classes and reflection fields
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.ServerTimestamp *;
}
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Preserve Google Play In-App Update & Credential Manager classes
-keep class com.google.android.play.core.** { *; }
-dontwarn com.google.android.play.core.**
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**

# Preserve Firebase & ML Kit safely
-keepclassmembers class com.google.firebase.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**

# Preserve WorkManager worker & AppWidget receiver instantiated by Android OS
-keep class com.example.update.UpdateCheckWorker { *; }
-keep class com.example.widget.PanguBalanceWidget { *; }
