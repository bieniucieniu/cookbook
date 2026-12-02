package com.bieniucieniu.cookbook.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.LocalShell
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.data.TextScale
import com.bieniucieniu.cookbook.mobile.data.ThemeChoice
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassMenuItem
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler

/**
 * The web app bar's trailing actions: reading size, theme, and the session (log in, or the
 * account menu with the email and Log out).
 */
@Composable
fun shellActions(): List<GlassAction> {
    val shell = LocalShell.current
    val session by shell.session.collectAsStateWithLifecycle()
    val theme by shell.theme.collectAsStateWithLifecycle()
    val scale by shell.textScale.collectAsStateWithLifecycle()
    val loggingIn by shell.loggingIn.collectAsStateWithLifecycle()
    val reading = GlassAction(
        id = "reading",
        label = "Text size",
        systemImage = "textformat.size",
        icon = Tabler.TextSize,
        menu = TextScale.entries.map { GlassMenuItem(it.label, { shell.setTextScale(it) }, selected = it == scale) },
    )
    val themeAction = GlassAction(
        id = "theme",
        label = "Theme",
        systemImage = if (theme == ThemeChoice.Dark) "moon" else "sun.max",
        icon = if (theme == ThemeChoice.Dark) Tabler.Moon else Tabler.Sun,
        menu = listOf(
            GlassMenuItem("Light", { shell.setTheme(ThemeChoice.Light) }, selected = theme == ThemeChoice.Light, icon = Tabler.Sun, systemImage = "sun.max"),
            GlassMenuItem("Dark", { shell.setTheme(ThemeChoice.Dark) }, selected = theme == ThemeChoice.Dark, icon = Tabler.Moon, systemImage = "moon"),
            GlassMenuItem("System", { shell.setTheme(ThemeChoice.System) }, selected = theme == ThemeChoice.System, icon = Tabler.DeviceDesktop, systemImage = "circle.lefthalf.filled"),
        ),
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
    return listOfNotNull(reading, themeAction, account)
}
