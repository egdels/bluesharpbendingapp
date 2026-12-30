# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile
#-keepattributes LineNumberTable,SourceFile
#-renamesourcefileattribute SourceFile

-keep class de.schliweb.bluesharpbendingapp.model.MainModel {
    *;
}

# The shared code can log through SLF4J and has a Dagger wiring for the desktop; the app uses
# neither and does not carry them. Lombok leaves a marker annotation on what it generates.
-dontwarn org.slf4j.**
-dontwarn dagger.**
-dontwarn javax.inject.**
-dontwarn lombok.**

-keepattributes SourceFile,LineNumberTable

# Ensure org.json (platform or bundled) is never obfuscated or shrunk in a way that changes method names
-keep class org.json.** { *; }
-dontwarn org.json.**

# NCNN (Basic Pitch chord engine): the native library finds these methods by their names.
-keep class de.schliweb.bluesharpbendingapp.utils.ncnn.NcnnNet {
    native <methods>;
}
