# whisper.cpp and llama.cpp find these classes and methods by their full names (Java_com_freedomfighter_...).
-keep class com.freedomfighter.readers.speech.whisper.WhisperLib { *; }
-keep class com.freedomfighter.readers.speech.whisper.VoicesLib { *; }
-keep class com.freedomfighter.readers.speech.summary.LlamaLib { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Settings, talk states and backup files store enum constants by name.
-keepclassmembers enum com.freedomfighter.readersdharma.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Crash reports with real line numbers (names are restored from mapping.txt).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
