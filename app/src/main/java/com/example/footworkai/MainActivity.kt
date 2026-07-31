package com.example.footworkai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.footworkai.navigation.AppNavigation
import com.example.footworkai.ui.theme.FootworkAiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FootworkAiTheme { AppNavigation() } }
    }
}
