package com.bieniucieniu.cookbook.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.LocalShell
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassMenuItem
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler

/**
 * The app bar's trailing actions: settings (theme and text size, the web's reading and theme
 * menus) and the session (log in, or the account menu with the email and Log out).
 */
@Composable
fun shellActions(onSettings: () -> Unit): List<GlassAction> {
    val shell = LocalShell.current
    val session by shell.session.collectAsStateWithLifecycle()
    val loggingIn by shell.loggingIn.collectAsStateWithLifecycle()
    val settings = GlassAction(
        id = "settings",
        label = "Settings",
        systemImage = "gearshape",
        icon = Tabler.Settings,
        onClick = onSettings,
    )
    val account = when (val s = session) {
        is Session.SignedIn -> GlassAction(
            id = "account",
            label = "Account",
            systemImage = "person.crop.circle",
            icon = Tabler.UserCircle,
            menu = listOf(
                GlassMenuItem(s.me.email, {}, enabled = false),
                GlassMenuItem("Log out", shell::logout, icon = Tabler.Logout, systemImage = "rectangle.portrait.and.arrow.right"),
            ),
        )
        Session.SignedOut -> GlassAction(
            id = "login",
            label = if (loggingIn) "Logging in…" else "Log in",
            systemImage = "person.crop.circle.badge.plus",
            icon = Tabler.UserCircle,
            onClick = shell::login,
            prominent = true,
        )
        Session.Unknown -> null
    }
    return listOfNotNull(settings, account)
}
