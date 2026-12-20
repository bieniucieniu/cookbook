package com.bieniucieniu.cookbook.mobile.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import com.mikepenz.markdown.m3.Markdown

/** The web's breakpoints (apps/web/src/m3-tokens.css): 600 / 840 / 1200 / 1600 dp. */
enum class WidthClass { Compact, Medium, Expanded, Large, ExtraLarge }

@Composable
fun widthClass(): WidthClass {
    val size = currentWindowAdaptiveInfo().windowSizeClass
    return when {
        size.isWidthAtLeastBreakpoint(1600) -> WidthClass.ExtraLarge
        size.isWidthAtLeastBreakpoint(1200) -> WidthClass.Large
        size.isWidthAtLeastBreakpoint(840) -> WidthClass.Expanded
        size.isWidthAtLeastBreakpoint(600) -> WidthClass.Medium
        else -> WidthClass.Compact
    }
}

val WidthClass.atLeastExpanded: Boolean get() = this >= WidthClass.Expanded

/** Page side padding: 16 dp, 24 from medium, as on the web (`px-4` / `px-6`). */
val WidthClass.gutter: Dp get() = if (this >= WidthClass.Medium) 24.dp else 16.dp

@Composable
fun PageLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** An icon tile, a title, a detail, and an optional action. The web's `EmptyState` / `ErrorBlock`. */
@Composable
fun PageMessage(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    error: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val container = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(64.dp).clip(MaterialTheme.shapes.large).background(container),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(32.dp)) }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 360.dp),
            )
        }
        action?.invoke()
    }
}

/** An icon and a short label, as in the recipe meta rows. */
@Composable
fun IconLabel(icon: ImageVector, text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** Markdown body text, as the web renders `description`, `notes`, and step `body`. */
@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Markdown(content = text, modifier = modifier.widthIn(max = 640.dp))
}

/** A − value + stepper. The web's `Stepper`. [label] names the value for screen readers; [showLabel] false shows the bare number. */
@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange, label: String, modifier: Modifier = Modifier, showLabel: Boolean = true) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(onClick = { onChange(value - 1) }, enabled = value > range.first, modifier = Modifier.size(36.dp)) {
            Icon(Tabler.Minus, contentDescription = "Fewer $label")
        }
        Text(if (showLabel) "$value $label" else "$value", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
        FilledTonalIconButton(onClick = { onChange(value + 1) }, enabled = value < range.last, modifier = Modifier.size(36.dp)) {
            Icon(Tabler.Plus, contentDescription = "More $label")
        }
    }
}

/** The filled number circle in front of a step title. */
@Composable
fun StepNumber(number: Int, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * A scrolling settings-style page: one centred column, at most 640 dp wide, with gutters and
 * 28 dp between [Section]s. [padding] is the scaffold's. imePadding keeps fields above the keyboard.
 */
@Composable
fun FormPage(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(padding)
                .padding(horizontal = widthClass().gutter, vertical = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(28.dp),
            content = content,
        )
    }
}

/** A titled group on a [FormPage]. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

/** A plain error message for a [Throwable], for snackbars and inline errors. */
fun Throwable.userMessage(): String = message?.takeIf { it.isNotBlank() } ?: "Something went wrong"
