package com.kritarth.clarity

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import com.kritarth.clarity.data.DefaultAppGraph
import com.kritarth.clarity.domain.repository.AppGraph

/** Application entry point: builds the dependency graph and makes sure background sync is scheduled. */
class App : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build(),
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build(),
            )
        }
        // DefaultAppGraph must construct lazily: no database or Keystore work happens in its constructor.
        graph = DefaultAppGraph(this)
        graph.scheduler.ensurePeriodicSync()
    }
}

/** Access to the app-wide graph from any Context (activities, workers, widgets). */
val Context.appGraph: AppGraph
    get() = (applicationContext as App).graph
