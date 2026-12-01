package com.bieniucieniu.cookbook.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.TextScale
import com.bieniucieniu.cookbook.mobile.data.ThemeChoice
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** App-wide state: session, theme, text size, and one-off messages for the snackbar. */
class ShellViewModel(private val auth: AuthRepository, private val prefs: Prefs) : ViewModel() {
    val session: StateFlow<Session> = auth.session
    val loggingIn: StateFlow<Boolean> = auth.busy
    val theme: StateFlow<ThemeChoice> = prefs.theme
    val textScale: StateFlow<TextScale> = prefs.textScale

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun login() {
        viewModelScope.launch { auth.login()?.let { _messages.send("Could not log in: $it") } }
    }

    fun logout() {
        viewModelScope.launch { auth.logout() }
    }

    fun setTheme(choice: ThemeChoice) {
        prefs.setTheme(choice)
    }

    fun setTextScale(scale: TextScale) {
        prefs.setTextScale(scale)
    }

    fun show(message: String) {
        _messages.trySend(message)
    }
}
