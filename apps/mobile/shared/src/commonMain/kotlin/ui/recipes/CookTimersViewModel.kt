package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.mobile.data.nowMillis
import com.bieniucieniu.cookbook.mobile.platform.TimerAlerts
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class CookTimer(val id: String, val label: String, val endsAt: Long) {
    fun remainingSeconds(now: Long): Int = ((endsAt - now + 999) / 1000).toInt().coerceAtLeast(0)
    fun done(now: Long): Boolean = now >= endsAt
}

/**
 * Cook mode timers. Scoped to the browse graph's back-stack entry, so they keep running while the
 * cook moves between steps. Each timer also schedules a system notification, so it still alerts
 * when the app is in the background.
 */
class CookTimersViewModel(private val alerts: TimerAlerts) : ViewModel() {
    private val _timers = MutableStateFlow(emptyList<CookTimer>())
    val timers: StateFlow<List<CookTimer>> = _timers.asStateFlow()

    private val _now = MutableStateFlow(nowMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    private val _finished = Channel<CookTimer>(Channel.BUFFERED)

    /** Each timer once, when it reaches zero while the app is open. */
    val finished: Flow<CookTimer> = _finished.receiveAsFlow()

    private val announced = mutableSetOf<String>()
    private var counter = 0

    init {
        viewModelScope.launch {
            while (isActive) {
                val now = nowMillis()
                _now.value = now
                for (timer in _timers.value) {
                    if (timer.done(now) && announced.add(timer.id)) _finished.trySend(timer)
                }
                delay(250)
            }
        }
    }

    fun start(label: String, seconds: Int) {
        alerts.requestPermission()
        val timer = CookTimer("timer-${++counter}", label, nowMillis() + seconds * 1000L)
        _timers.update { it + timer }
        alerts.schedule(timer.id, "Timer done: ${timer.label}", timer.endsAt)
    }

    fun stop(id: String) {
        _timers.update { list -> list.filterNot { it.id == id } }
        announced.remove(id)
        alerts.cancel(id)
    }

    override fun onCleared() {
        _timers.value.forEach { alerts.cancel(it.id) }
    }
}
