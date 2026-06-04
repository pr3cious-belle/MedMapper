package com.bellease.medmapper

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.bellease.medmapper.ui.DashboardScreen
import com.bellease.medmapper.ui.SignInScreen
import com.bellease.medmapper.ui.SignUpScreen
import com.bellease.medmapper.ui.theme.MedMapperTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val user by viewModel.user.collectAsState()
            val settings by viewModel.settings.collectAsState()
            val navController = rememberNavController()

            // Handle "Keep screen on"
            LaunchedEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Detect login state and navigate
            LaunchedEffect(user) {
                if (user != null) {
                    navController.navigate("dashboard") {
                        popUpTo("signin") { inclusive = true }
                    }
                } else {
                    navController.navigate("signin") {
                        popUpTo(0)
                    }
                }
            }

            MedMapperTheme {
                // Handle "Large text" by providing a custom density if enabled
                val density = LocalDensity.current
                val customDensity = if (settings.useLargeText) {
                    Density(density.density, density.fontScale * 1.5f)
                } else {
                    density
                }

                CompositionLocalProvider(LocalDensity provides customDensity) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        NavHost(navController = navController, startDestination = "signin") {
                            composable("signin") {
                                SignInScreen(
                                    viewModel = viewModel,
                                    onNavigateToSignUp = { navController.navigate("signup") },
                                    onLoginSuccess = { /* Managed by user LaunchedEffect */ }
                                )
                            }
                            composable("signup") {
                                SignUpScreen(
                                    viewModel = viewModel,
                                    onNavigateToSignIn = { navController.popBackStack() },
                                    onSignUpSuccess = { /* Automatically navigates to dashboard via LaunchedEffect(user) */ }
                                )
                            }
                            composable("dashboard") {
                                DashboardScreen(viewModel = viewModel)
                            }
                        }
                    }
                }
            }
        }
    }
}
