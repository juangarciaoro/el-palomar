package com.juangarciaoro.elpalomar

import android.app.Application

class PalomarApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer()
    }
}
