package com.corelearnly.brain

import android.app.Application

class BrainApp : Application() {
    lateinit var container: AppContainer
        private set

    /** Null while the container is still being built (its own start-up work may ask). */
    val containerOrNull: AppContainer? get() = if (::container.isInitialized) container else null

    override fun onCreate() {
        super.onCreate()
        com.corelearnly.brain.notify.Notify.channels(this)
        container = AppContainer(this)
        com.corelearnly.brain.feature.voice.Shortcuts.publish(this)
    }
}
