package com.acgstudio.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.acgstudio.mobile.ui.ACGStudioApp
import com.acgstudio.mobile.ui.theme.ACGStudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ACGStudioTheme {
                ACGStudioApp()
            }
        }
    }
}
