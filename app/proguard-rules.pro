# Shrinking is on to remove unused library code and icons. CleanSpace's own classes are kept whole:
# they are small, and keeping them avoids surprises with Room, WorkManager and saved JSON.
-keep class com.cleanspace.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature, SourceFile, LineNumberTable

# Annotation-only libraries referenced by dependencies but not shipped on Android.
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.jetbrains.annotations.**
