# R8 rules for Clarity (release builds: isMinifyEnabled + isShrinkResources).

# SQLCipher: native code looks up these classes/methods by name through JNI.
-keep class net.zetetic.database.** { *; }
-keepclassmembers class net.zetetic.database.** { native <methods>; }

# Room: RoomDatabase implementations (generated *_Impl) are created reflectively through their
# no-arg constructor (Room.databaseBuilder -> Class.getDeclaredConstructor()). WorkManager's own
# WorkDatabase_Impl is created the same way during androidx.startup initialization.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }
-keep class com.kritarth.clarity.data.db.ClarityDatabase_Impl { <init>(); }

# WorkManager: workers are instantiated reflectively with (Context, WorkerParameters).
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# androidx.startup: initializers are instantiated reflectively from manifest metadata.
-keep class * implements androidx.startup.Initializer { <init>(); }

# Glance: receivers are created by the framework; widgets and action callbacks are created
# reflectively (actionRunCallback / GlanceAppWidget lookups by class name).
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { <init>(); }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { <init>(); }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }

# Components referenced only from the manifest.
-keep class com.kritarth.clarity.App
-keep class com.kritarth.clarity.MainActivity
-keep class com.kritarth.clarity.widget.ClaritySmallWidgetReceiver
-keep class com.kritarth.clarity.widget.ClarityMediumWidgetReceiver
-keep class com.kritarth.clarity.tile.ClarityTileService

# The Application class instantiates the graph reflectively-free, but keep its public constructor
# stable for diagnostics.
-keep class com.kritarth.clarity.data.DefaultAppGraph { <init>(android.content.Context); }

# Keep line numbers for crash diagnosis done locally; strip the source file name.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
