package com.karaoke

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.karaoke.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
        Engine.micGain = prefs.getFloat("vol", 1f)
        Engine.jitterPrime = when (prefs.getInt("jitterMode", 1)) { 0 -> 2; 2 -> 8; else -> 4 }
        Fx.init(applicationContext)
        setContent { KaraokeTheme { App() } }
    }
}

@Composable
private fun App() {
    var screen by rememberSaveable { mutableStateOf("home") }
    BackHandler(enabled = screen != "home") { screen = "home" }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (screen) {
            "mic" -> MicScreen { screen = "home" }
            "player" -> PlayerScreen { screen = "home" }
            else -> HomeScreen({ screen = "mic" }, { screen = "player" })
        }
    }
}
