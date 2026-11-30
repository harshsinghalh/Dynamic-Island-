package com.akira.island.ui

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.akira.island.data.SettingsRepo
import com.akira.island.service.KeepAliveService

/** Entry point for the Dynamic Liquid Glass companion experience. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SettingsRepo.init(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { ProductTheme { ProductApp() } }
    }

    override fun onResume() {
        super.onResume()
        KeepAliveService.sync(this)
    }
}
