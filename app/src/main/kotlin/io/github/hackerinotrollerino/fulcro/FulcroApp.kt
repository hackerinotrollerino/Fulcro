package io.github.hackerinotrollerino.fulcro

import android.app.Application
import io.github.hackerinotrollerino.fulcro.updates.Updater

class FulcroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Updater.schedule(this)
    }
}
