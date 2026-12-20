# Readium is reflection-heavy (and ReaderActivity calls into it by method name): keep it whole.
-keep class org.readium.** { *; }
-keep class com.nosferatu.launcher.reader.** { *; }
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
-dontwarn nl.siegmann.**
