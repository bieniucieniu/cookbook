package com.bieniucieniu.cookbook.mobile.feature.recipes.cook

import com.bieniucieniu.cookbook.mobile.data.nowMillis
import com.bieniucieniu.cookbook.mobile.platform.TimerAlerts
import com.bieniucieniu.cookbook.mobile.ui.common.Message
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

data class CookTimer(val id: String, val label: String, val endsAt: Long) {
    fun remainingSeconds(now: Long): Int = ((endsAt - now + 999) / 1000).toInt().coerceAtLeast(0)
    fun done(now: Long): Boolean = now >= endsAt
}

/**
 * Cook mode timers, app-wide: they keep running, and say when they are done, after the cook
 * leaves cook mode. Each timer also schedules a system notification, so it still alerts when
 * the app is in the background. [scope] is the app graph's; closing the graph cancels the alerts.
 */
class CookTimers(private val alerts: TimerAlerts, private val messenger: Messenger, scope: CoroutineScope) {
    val timers: StateFlow<List<CookTimer>> field = MutableStateFlow(emptyList<CookTimer>())

    val now: StateFlow<Long> field = MutableStateFlow(nowMillis())

    private val announced = mutableSetOf<String>()
    private var counter = 0

    init {
        // Tick only while a timer runs; an empty list parks the loop until the next start().
        scope.launch {
            timers.collectLatest { timers ->
                while (timers.isNotEmpty()) {
                    val now = nowMillis()
                    this@CookTimers.now.value = now
                    for (timer in timers) {
                        if (timer.done(now) && announced.add(timer.id)) {
                            messenger.show(
                                Message(
                                    "Timer done: ${timer.label}",
                                    action = "Stop",
                                    onAction = { stop(timer.id) })
                            )
                        }
                    }
                    delay(250.milliseconds)
                }
            }
        }
    }

    fun start(label: String, seconds: Int) {
        alerts.requestPermission()
        val start = nowMillis()
        now.value = start
        val timer = CookTimer("timer-${++counter}", label, start + seconds * 1000L)
        timers.update { it + timer }
        alerts.schedule(timer.id, "Timer done: ${timer.label}", timer.endsAt)
    }

    fun stop(id: String) {
        timers.update { list -> list.filterNot { it.id == id } }
        announced.remove(id)
        alerts.cancel(id)
    }

    fun cancelAll() {
        timers.value.forEach { alerts.cancel(it.id) }
        timers.value = emptyList()
    }
}
