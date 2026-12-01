package io.github.w3irdrobot.damnyou15s

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.w3irdrobot.damnyou15s.ui.AppNavHost
import io.github.w3irdrobot.damnyou15s.ui.theme.DamnYouTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is dark only, so the system bars always get light icons.
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)
        super.onCreate(savedInstanceState)
        val container = (application as DamnYouApplication).container
        setContent {
            DamnYouTheme {
                AppNavHost(container)
            }
        }
    }
}
