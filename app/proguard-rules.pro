# Preserve line numbers and source file names for Play Console crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Google Play Core In-App Updates
-keep class com.google.android.play.core.** { *; }
-dontwarn com.google.android.play.core.**
