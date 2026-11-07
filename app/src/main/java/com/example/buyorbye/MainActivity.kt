package com.example.buyorbye

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.buyorbye.ui.AppFlow
import com.example.buyorbye.ui.theme.BuyOrByeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
        )
        setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                AppFlow(
                    onGoogleLoginClick = {
                        // Connect Google authentication here when it is implemented.
                    },
                    onNewWishClick = {
                        // Connect the New Wish destination when it is implemented.
                    },
                    onWishClick = {
                        // Connect the Wish Detail destination when it is implemented.
                    },
                )
            }
        }
    }
}
