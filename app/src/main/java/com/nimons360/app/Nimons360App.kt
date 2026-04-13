package com.nimons360.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import org.osmdroid.config.Configuration

@HiltAndroidApp
class Nimons360App : Application() {

    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().apply {
            load(this@Nimons360App, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = packageName
        }
    }
}
