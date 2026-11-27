# R8 rules for Clarity (release builds: isMinifyEnabled + isShrinkResources).

# SQLCipher: native code looks up these classes/methods by name through JNI.
-keep class net.zetetic.database.** { *; }
-keepclassmembers class net.zetetic.database.** { native <methods>; }

# Components referenced only from the manifest.
-keep class com.kritarth.clarity.App
-keep class com.kritarth.clarity.MainActivity
-keep class com.kritarth.clarity.widget.ClaritySmallWidgetReceiver
-keep class com.kritarth.clarity.widget.ClarityMediumWidgetReceiver

# The Application class instantiates the graph reflectively-free, but keep its public constructor
# stable for diagnostics.
-keep class com.kritarth.clarity.data.DefaultAppGraph { <init>(android.content.Context); }

# Keep line numbers for crash diagnosis done locally; strip the source file name.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
