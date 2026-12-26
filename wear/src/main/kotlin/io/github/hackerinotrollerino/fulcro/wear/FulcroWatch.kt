package io.github.hackerinotrollerino.fulcro.wear

import android.app.Application
import io.github.hackerinotrollerino.fulcro.updates.Updater

class FulcroWatch : Application() {
    override fun onCreate() {
        super.onCreate()
        WaterWatch.open(this)
        WaterWatch.channel()
        Updater.schedule(this)
    }
}
