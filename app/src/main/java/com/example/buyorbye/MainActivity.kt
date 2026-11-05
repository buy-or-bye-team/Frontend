package com.example.buyorbye

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.buyorbye.ui.login.LoginRoute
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
                LoginRoute(
                    onLoginSuccess = {
                        // Connect future navigation here after a destination is defined.
                    },
                    onSignUpClick = {
                        // Connect the future Sign Up screen here.
                    },
                    onGoogleLoginClick = {
                        // Connect Google authentication here when it is implemented.
                    },
                )
            }
        }
    }
}
