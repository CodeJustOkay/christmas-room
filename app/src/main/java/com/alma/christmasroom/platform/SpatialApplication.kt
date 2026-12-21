package com.alma.christmasroom.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.alma.christmasroom.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
