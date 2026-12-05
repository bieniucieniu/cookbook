package com.bieniucieniu.cookbook.mobile.ui.common

import androidx.compose.ui.window.DialogProperties

actual fun sheetDialogProperties(): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
