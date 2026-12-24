package com.example.convoy.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.convoy.service.ForegroundLocationService
import com.example.convoy.ui.screens.AuthScreen
import com.example.convoy.ui.screens.CreateConvoyScreen
import com.example.convoy.ui.screens.HomeScreen
import com.example.convoy.ui.screens.JoinConvoyScreen
import com.example.convoy.ui.screens.MainConvoyMapScreen
import com.example.convoy.ui.screens.ProfileScreen
import com.example.convoy.viewmodel.AuthViewModel
import com.example.convoy.viewmodel.ConvoyMapViewModel
import com.example.convoy.viewmodel.HomeViewModel
import com.example.convoy.viewmodel.VoiceViewModel

@Composable
fun ConvoyNavHost(
    navController: NavHostController = rememberNavController(),
    authViewModel: AuthViewModel = viewModel(),
    homeViewModel: HomeViewModel = viewModel(),
    mapViewModel: ConvoyMapViewModel = viewModel(),
    voiceViewModel: VoiceViewModel = viewModel()
) {
    val context = LocalContext.current
    val currentUser by authViewModel.currentUser.collectAsState()
    val startDestination = if (currentUser != null) Screen.Home.route else Screen.Auth.route

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Auth.route) {
            AuthScreen(
                viewModel = authViewModel,
                onAuthSuccess = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Auth.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Home.route) {
            HomeScreen(
                viewModel = homeViewModel,
                onProfileClick = { navController.navigate(Screen.Profile.route) },
                onCreateConvoyClick = { navController.navigate(Screen.CreateConvoy.route) },
                onJoinConvoyClick = { navController.navigate(Screen.JoinConvoy.route) },
                onMapClick = {
                    ForegroundLocationService.startService(context)
                    navController.navigate(Screen.MainMap.route)
                },
                onSignOutClick = {
                    ForegroundLocationService.stopService(context)
                    navController.navigate(Screen.Auth.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Profile.route) {
            ProfileScreen(
                viewModel = authViewModel,
                onBackClick = { navController.popBackStack() },
                onSignedOut = {
                    ForegroundLocationService.stopService(context)
                    navController.navigate(Screen.Auth.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.CreateConvoy.route) {
            CreateConvoyScreen(
                viewModel = homeViewModel,
                onBackClick = { navController.popBackStack() },
                onConvoyCreated = {
                    ForegroundLocationService.startService(context)
                    navController.navigate(Screen.MainMap.route) {
                        popUpTo(Screen.Home.route)
                    }
                }
            )
        }

        composable(Screen.JoinConvoy.route) {
            JoinConvoyScreen(
                viewModel = homeViewModel,
                onBackClick = { navController.popBackStack() },
                onConvoyJoined = {
                    ForegroundLocationService.startService(context)
                    navController.navigate(Screen.MainMap.route) {
                        popUpTo(Screen.Home.route)
                    }
                }
            )
        }

        composable(Screen.MainMap.route) {
            MainConvoyMapScreen(
                mapViewModel = mapViewModel,
                voiceViewModel = voiceViewModel,
                onLeaveConvoy = {
                    ForegroundLocationService.stopService(context)
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.MainMap.route) { inclusive = true }
                    }
                }
            )
        }
    }
}
