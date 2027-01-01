# Text recognition: the native Tesseract and Leptonica code looks up these classes,
# fields and methods by name, so they must be neither removed nor renamed.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# Settings shows the exception's class name when it has no message: keep it readable.
-keepnames class * extends java.lang.Throwable

# Readable line numbers in crash reports.
-keepattributes SourceFile,LineNumberTable
