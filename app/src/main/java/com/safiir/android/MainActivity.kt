package com.safiir.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.safiir.android.app.AppContainer
import com.safiir.android.ui.SafiirNavHost
import com.safiir.android.ui.theme.SafiirTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container: AppContainer = (application as SafiirApp).container
        setContent {
            SafiirTheme {
                SafiirNavHost(container = container)
            }
        }
    }
}
