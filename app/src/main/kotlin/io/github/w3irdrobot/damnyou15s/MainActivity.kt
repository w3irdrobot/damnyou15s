package io.github.w3irdrobot.damnyou15s

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import io.github.w3irdrobot.damnyou15s.ui.theme.DamnYouTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DamnYouTheme {
                Text("Damn You, 15s")
            }
        }
    }
}
