package com.bieniucieniu.cookbook.mobile.ui.common

import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * One snackbar. [action] adds a button that calls [onAction]; [onDismiss] runs when it goes away
 * any other way. [indefinite] keeps it until the user acts. With [owner], it is withdrawn when
 * that job ends (a view model's scope), so a screen's message does not outlive the screen.
 */
class Message(
    val text: String,
    val action: String? = null,
    val onAction: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val indefinite: Boolean = false,
    val owner: Job? = null,
)

/**
 * App-wide one-off messages. View models and services report failures here instead of returning
 * error strings to their screens; the shell shows them, one at a time, in its snackbar.
 */
class Messenger {
    private val queue = Channel<Message>(Channel.BUFFERED)

    val messages: Flow<Message> = queue.receiveAsFlow()

    fun show(text: String) {
        queue.trySend(Message(text))
    }

    fun show(message: Message) {
        queue.trySend(message)
    }
}
