package com.safiir.android

import android.app.Application
import com.safiir.android.app.AppContainer

class SafiirApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
