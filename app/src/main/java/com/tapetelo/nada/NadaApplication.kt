package com.tapetelo.nada

import android.app.Application
import com.tapetelo.nada.eq.AudioEffectsManager

class NadaApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Load the saved equalizer state up front so it can be applied
        // the moment PlaybackService attaches the effects.
        AudioEffectsManager.init(this)
    }
}
