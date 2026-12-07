package com.kritarth.clarity.data.usage

import com.kritarth.clarity.domain.model.AppEventType
import com.kritarth.clarity.domain.model.RawAppEvent

/**
 * Folds per-activity lifecycle events into per-package foreground/background events. Pure Kotlin.
 *
 * The platform reports ACTIVITY_RESUMED/PAUSED/STOPPED for every activity, and when an app moves from one of its
 * own activities to another, the old activity's STOPPED arrives *after* the new one's RESUMED. Treating each
 * STOPPED as "the app left" would cut the app's foreground time short, so a package is considered foreground
 * while at least one of its activities is resumed:
 *
 * - RESUMED of an activity: when it is the package's first resumed activity, emit FOREGROUND.
 * - PAUSED/STOPPED of an activity: remove it; when the package then has none left, emit BACKGROUND. A stop for an
 *   activity this folder never saw resume (the resume was in an earlier query chunk) while the package has no
 *   resumed activity also emits BACKGROUND, so intervals opened in another chunk still close; the calculator
 *   ignores a BACKGROUND without an open interval.
 *
 * One instance folds one ordered stream; create a new one per query.
 */
internal class ActivityLifecycleFolder {

    private val resumed = HashMap<String, MutableSet<String>>()

    /** @return the event to record for this lifecycle step, or null when the package's state did not change. */
    fun onResumed(packageName: String, activity: String?, timestampMs: Long): RawAppEvent? {
        val set = resumed.getOrPut(packageName) { HashSet() }
        val wasEmpty = set.isEmpty()
        set.add(activity ?: UNKNOWN_ACTIVITY)
        return if (wasEmpty) RawAppEvent(AppEventType.FOREGROUND, timestampMs, packageName) else null
    }

    fun onPausedOrStopped(packageName: String, activity: String?, timestampMs: Long): RawAppEvent? {
        val set = resumed[packageName]
        if (set == null || set.isEmpty()) {
            return RawAppEvent(AppEventType.BACKGROUND, timestampMs, packageName)
        }
        val removed = set.remove(activity ?: UNKNOWN_ACTIVITY)
        return if (removed && set.isEmpty()) RawAppEvent(AppEventType.BACKGROUND, timestampMs, packageName) else null
    }

    private companion object {
        const val UNKNOWN_ACTIVITY = ""
    }
}
