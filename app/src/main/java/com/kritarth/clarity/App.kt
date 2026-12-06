package com.kritarth.clarity

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import com.kritarth.clarity.data.DefaultAppGraph
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.FeatureGraph

/** Application entry point: builds the dependency graph and makes sure background work is scheduled. */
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
        // v1.1: bedtime reminder and weekly report. Only enqueues a WorkManager job; reads no settings here.
        featureGraph.nudgeScheduler.ensureNudgesScheduled()
    }
}

/** Access to the app-wide graph from any Context (activities, workers, widgets). */
val Context.appGraph: AppGraph
    get() = (applicationContext as App).graph

/**
 * Access to the v1.1 contracts. DefaultAppGraph implements both [AppGraph] and [FeatureGraph]; anything else is a
 * wiring bug and fails loudly instead of returning fake data.
 */
val Context.featureGraph: FeatureGraph
    get() = appGraph as? FeatureGraph
        ?: error("The app graph (${appGraph.javaClass.name}) does not implement FeatureGraph")
