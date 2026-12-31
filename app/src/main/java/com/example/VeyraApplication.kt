package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.di.VeyraAppContainer

class VeyraApplication : Application() {
  lateinit var container: VeyraAppContainer
    private set

  private var startedActivityCount = 0

  override fun onCreate() {
    super.onCreate()
    container = VeyraAppContainer(this)
    container.autoSyncCoordinator.start()

    registerActivityLifecycleCallbacks(
      object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        override fun onActivityStarted(activity: Activity) {
          if (startedActivityCount == 0) {
            container.onAppForegroundChanged(true)
          }
          startedActivityCount++
        }

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) {
          startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
          if (startedActivityCount == 0 && !activity.isChangingConfigurations) {
            container.onAppForegroundChanged(false)
          }
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
      }
    )
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (::container.isInitialized) {
      container.onTrimMemory(level)
    }
  }
}
