package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.auth.AuthGateState
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.InitialSetupScreen
import com.example.ui.auth.LoginScreen
import com.example.ui.navigation.ShopScanMainScaffold
import com.example.ui.theme.ShopScanTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val authViewModel: AuthViewModel = hiltViewModel()
            val authState by authViewModel.authState.collectAsStateWithLifecycle()
            val errorMessage by authViewModel.errorMessage.collectAsStateWithLifecycle()
            val isBusy by authViewModel.isBusy.collectAsStateWithLifecycle()

            val themeMode = (authState as? AuthGateState.Authenticated)?.settings?.themeMode ?: "SYSTEM"

            ShopScanTheme(themeMode = themeMode) {
                when (val state = authState) {
                    AuthGateState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    AuthGateState.NeedsInitialSetup -> {
                        InitialSetupScreen(
                            isBusy = isBusy,
                            errorMessage = errorMessage,
                            onCompleteSetup = authViewModel::completeInitialSetup
                        )
                    }
                    is AuthGateState.NeedsLogin -> {
                        LoginScreen(
                            businessName = state.businessName,
                            lastUsername = state.lastUsername,
                            isBusy = isBusy,
                            errorMessage = errorMessage,
                            onLogin = authViewModel::login
                        )
                    }
                    is AuthGateState.Authenticated -> {
                        ShopScanMainScaffold(
                            currentUser = state.user,
                            settings = state.settings,
                            onLogout = { authViewModel.logout(state.user) }
                        )
                    }
                }
            }
        }
    }
}
