package com.madruga.smartapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.madruga.smartapp.ui.SmartAppRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF126B5B),
                    onPrimary = Color.White,
                    secondary = Color(0xFF3C7770),
                    background = Color(0xFFF5F7F6),
                    surface = Color.White,
                    error = Color(0xFFB3261E)
                )
            ) {
                SmartAppRoot()
            }
        }
    }
}
