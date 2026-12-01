package io.github.w3irdrobot.damnyou15s

import android.app.Application

class DamnYouApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
