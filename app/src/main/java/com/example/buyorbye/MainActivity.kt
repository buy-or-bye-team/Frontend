package com.example.buyorbye

import android.graphics.Color
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.buyorbye.data.auth.AuthRepositoryProvider
import com.example.buyorbye.ui.AppFlow
import com.example.buyorbye.ui.theme.BuyOrByeTheme

class MainActivity : ComponentActivity() {
    private var firebaseAuthDevelopment = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        firebaseAuthDevelopment = FirebaseRuntimeMode.isEnabled(
            firebaseByDefault = resources.getBoolean(R.bool.firebase_default_mode),
            isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
            requested = savedInstanceState?.getBoolean(FIREBASE_AUTH_DEVELOPMENT_EXTRA)
                ?: intent.getBooleanExtra(FIREBASE_AUTH_DEVELOPMENT_EXTRA, false),
        )
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
        )
        setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                AppFlow(
                    authRepositoryProvider = if (firebaseAuthDevelopment) {
                        AuthRepositoryProvider.firebaseDevelopment()
                    } else {
                        AuthRepositoryProvider.Mock
                    },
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(FIREBASE_AUTH_DEVELOPMENT_EXTRA, firebaseAuthDevelopment)
        super.onSaveInstanceState(outState)
    }

    companion object {
        const val FIREBASE_AUTH_DEVELOPMENT_EXTRA = "com.example.buyorbye.FIREBASE_AUTH_DEVELOPMENT"
    }
}
