package com.example.convoy.ui

sealed class Screen(val route: String) {
    object Auth : Screen("auth")
    object Home : Screen("home")
    object Profile : Screen("profile")
    object CreateConvoy : Screen("create_convoy")
    object JoinConvoy : Screen("join_convoy")
    object MainMap : Screen("main_map")
}
