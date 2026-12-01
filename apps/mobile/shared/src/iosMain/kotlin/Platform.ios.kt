package com.bieniucieniu.cookbook.mobile

/** The iOS simulator shares the host network. */
actual fun platformBaseUrl(): String = "http://127.0.0.1:8080"
