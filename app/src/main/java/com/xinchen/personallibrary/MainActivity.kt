package com.xinchen.personallibrary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.xinchen.personallibrary.ui.XinchenApp
import com.xinchen.personallibrary.ui.theme.XinchenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            XinchenTheme(dynamicColor = false) {
                XinchenApp()
            }
        }
    }
}
