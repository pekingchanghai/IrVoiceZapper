package com.eric.irzapper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.eric.irzapper.ui.IrZapperTheme
import com.eric.irzapper.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IrZapperTheme {
                MainScreen()
            }
        }
    }
}
