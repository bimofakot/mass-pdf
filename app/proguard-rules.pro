# ==============================================================================
# Mass PDF — ProGuard / R8 Rules
# ==============================================================================

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Pertahankan seluruh kelas dan anggota yang ditandai @Keep
-keep @androidx.annotation.Keep class * {
    *;
}
-keepclassmembers @androidx.annotation.Keep class * {
    *;
}

# Model JSON GitHub Releases API & Adapter Moshi / Retrofit
-keep class com.massbim.masspdf.update.GitHubReleaseResponse { *; }
-keep class com.massbim.masspdf.update.GitHubReleaseAsset { *; }
-keep class com.massbim.masspdf.update.*JsonAdapter { *; }
-keep interface com.massbim.masspdf.update.GitHubUpdateApi { *; }
-keepclassmembers class com.massbim.masspdf.update.** {
    @com.squareup.moshi.Json <fields>;
}

# Room Database Entities, DAO, dan Implementasi Terbentuk
-keep class com.massbim.masspdf.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Retrofit & OkHttp
-keepattributes Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn okhttp3.internal.platform.**
-dontwarn okio.**

# PdfBox-Android & BouncyCastle (pure-JVM text search & password decryption)
-keep class com.tom_roush.pdfbox.** { *; }
-keep class org.apache.pdfbox.** { *; }
-keepclassmembers class com.tom_roush.pdfbox.util.* { *; }
-keepclassmembers class org.apache.pdfbox.util.* { *; }
-keep class org.bouncycastle.** { *; }
-keep class org.spongycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn org.spongycastle.**
-dontwarn com.gemalto.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn sun.java2d.**
-dontwarn org.w3c.dom.**
