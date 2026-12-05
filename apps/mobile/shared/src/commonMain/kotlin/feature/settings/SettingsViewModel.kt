package com.bieniucieniu.cookbook.mobile.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.data.ApiOrigin
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.TextScale
import com.bieniucieniu.cookbook.mobile.data.ThemeChoice
import com.bieniucieniu.cookbook.mobile.data.normalizeOrigin
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The account, device settings (theme, text size), and in debug builds the API origin. */
class SettingsViewModel(
    private val prefs: Prefs,
    private val origin: ApiOrigin,
    private val auth: AuthRepository,
    private val messenger: Messenger,
) : ViewModel() {
    val session: StateFlow<Session> = auth.session
    val loggingIn: StateFlow<Boolean> = auth.busy
    val theme: StateFlow<ThemeChoice> = prefs.theme
    val textScale: StateFlow<TextScale> = prefs.textScale

    val apiOrigin: String get() = origin.current
    val buildDefault: String get() = origin.buildDefault
    val apiPresets: List<String> get() = origin.presets
    val apiEditable: Boolean get() = origin.editable

    private val _switching = MutableStateFlow(false)
    val switching: StateFlow<Boolean> = _switching.asStateFlow()

    fun login() {
        viewModelScope.launch { auth.login()?.let { messenger.show("Could not log in: $it") } }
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

    /**
     * Points the app at [input] (null: the build's origin). Returns an error for an invalid
     * origin. A token and cached data belong to the server that issued them, so switching signs
     * out and clears the cache first; then the app graph, this view model included, is rebuilt.
     */
    fun switchApi(input: String?): String? {
        val target = if (input == null) null else normalizeOrigin(input) ?: return "Enter an origin like https://cookbook.example.com"
        if ((target ?: origin.buildDefault) == origin.current) {
            origin.switchTo(target)
            return null
        }
        if (_switching.value) return null
        _switching.value = true
        viewModelScope.launch {
            auth.forgetServer()
            origin.switchTo(target)
        }
        return null
    }
}
