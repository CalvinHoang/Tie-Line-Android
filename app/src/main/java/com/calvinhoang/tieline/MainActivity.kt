package com.calvinhoang.tieline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.calvinhoang.tieline.ui.TieLineApp
import com.calvinhoang.tieline.ui.TieLineTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TieLineTheme {
                TieLineApp()
            }
        }
    }
}

