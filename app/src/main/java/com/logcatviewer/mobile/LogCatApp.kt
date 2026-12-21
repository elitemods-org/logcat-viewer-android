package com.logcatviewer.mobile

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.logcatviewer.mobile.data.BackendManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LogCatApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        BackendManager.init(this)
        // Root/Shizuku detection can trigger a permission prompt. Run it after
        // the first activity is resumed (foreground), not while the process is
        // still starting: some root managers reject or time out requests made
        // by a not-yet-visible app.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var detected = false

            override fun onActivityResumed(activity: Activity) {
                if (detected) return
                detected = true
                scope.launch { BackendManager.detect(this@LogCatApp) }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
