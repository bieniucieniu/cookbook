package com.bieniucieniu.cookbook.mobile.domain

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Port of `apps/web/src/lib/units.ts`. */
enum class UnitGroup(val label: String) { Mass("Weight"), Volume("Volume"), Count("Count") }

data class UnitOption(val value: String, val group: UnitGroup)

/** Suggestions only. `unit` stays free text on the wire. */
val units: List<UnitOption> = listOf(
    UnitOption("g", UnitGroup.Mass),
    UnitOption("kg", UnitGroup.Mass),
    UnitOption("ml", UnitGroup.Volume),
    UnitOption("l", UnitGroup.Volume),
    UnitOption("tsp", UnitGroup.Volume),
    UnitOption("tbsp", UnitGroup.Volume),
    UnitOption("cup", UnitGroup.Volume),
    UnitOption("pcs", UnitGroup.Count),
    UnitOption("clove", UnitGroup.Count),
    UnitOption("pinch", UnitGroup.Count),
)

fun formatQty(qty: Double): String {
    if (qty == floor(qty) && !qty.isInfinite()) return qty.toLong().toString()
    val rounded = (qty * 100).roundToLong() / 100.0
    if (rounded == floor(rounded)) return rounded.toLong().toString()
    return rounded.toString()
}

/** Ingredients scale with cooks. Times and tools do not. */
fun scaleQty(qty: Double, fromCooks: Int, toCooks: Int): Double =
    if (fromCooks <= 0) qty else qty * toCooks / fromCooks

fun scaleAmount(qty: Double?, fromCooks: Int, toCooks: Int): Double? = qty?.let { scaleQty(it, fromCooks, toCooks) }

fun formatAmount(qty: Double?, unit: String?): String =
    listOfNotNull(qty?.let(::formatQty), unit?.takeIf { it.isNotEmpty() }).joinToString(" ")

fun formatDuration(seconds: Int): String {
    val minutes = (seconds / 60.0).roundToInt()
    if (minutes < 60) return "$minutes min"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) "$hours h" else "$hours h $rest min"
}

/** A min–max range of durations, or one duration when both ends read the same. */
fun formatSpan(minSeconds: Int, maxSeconds: Int): String {
    val min = formatDuration(minSeconds)
    val max = formatDuration(maxSeconds)
    return if (min == max) min else "$min–$max"
}

/** `mm:ss`, or `h:mm:ss` from an hour, for running timers. */
fun formatClock(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    fun two(n: Int) = n.toString().padStart(2, '0')
    return if (h > 0) "$h:${two(m)}:${two(sec)}" else "${two(m)}:${two(sec)}"
}

val durationPresets: List<Int> = listOf(1, 2, 5, 10, 15, 20, 30, 45, 60, 90, 120).map { it * 60 }
