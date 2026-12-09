package com.aiohub.psm.vpn.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val labelRes: Int, val icon: ImageVector? = null) {
    data object Splash : Screen("splash", 0)
    data object Home : Screen("home", com.aiohub.psm.vpn.R.string.home, Icons.Filled.Home)
    data object Servers : Screen("servers", com.aiohub.psm.vpn.R.string.servers, Icons.Filled.List)
    data object Redeem : Screen("redeem", com.aiohub.psm.vpn.R.string.redeem, Icons.Filled.Key)
    data object Settings : Screen("settings", com.aiohub.psm.vpn.R.string.settings, Icons.Filled.Settings)
    data object Contact : Screen("contact", com.aiohub.psm.vpn.R.string.contact, Icons.Filled.Contacts)

    companion object {
        /**
         * Computed (not a static-init `val`): the list is built lazily on
         * first access, AFTER all the `data object` singletons are fully
         * initialised. A `val` here was initialised from the `Screen`
         * static initialiser, which reads the objects' `INSTANCE` fields
         * while the class is still loading — on some devices one of them
         * was still null, crashing the bottom nav with an NPE on
         * `item.route`. A getter cannot observe that half-built state.
         */
        val bottomNavItems: List<Screen>
            get() = listOf(Home, Servers, Redeem, Settings, Contact)
    }
}
