package com.example.offring.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.offring.R
import com.example.offring.ui.theme.Dimens
import com.example.offring.ui.theme.OffRingTheme

/** Columna desplazable con margen de 20 dp, secciones de 24 dp y ancho máximo de 600 dp (RV-08). */
@Composable
fun ScreenContainer(
    title: String?,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    eyebrow: String? = null,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = Dimens.maxContent)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = Dimens.margin, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.section),
        ) {
            if (onBack != null || eyebrow != null || title != null) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.base)) {
                    if (onBack != null) BackButton(onBack)
                    if (eyebrow != null) {
                        Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelSmall, color = OffRingTheme.colors.action)
                    }
                    if (title != null) ScreenTitle(title)
                }
            }
            content()
            Spacer(Modifier.heightIn(min = Dimens.base))
        }
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        color = OffRingTheme.colors.textPrimary,
    )
}

/** Alternativa visible al gesto Atrás (RV-09). */
@Composable
fun BackButton(onBack: () -> Unit) {
    TextButton(
        onClick = onBack,
        modifier = Modifier.heightIn(min = Dimens.touch),
        contentPadding = PaddingValues(start = 0.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Icon(painterResource(R.drawable.ic_back), contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.action_back))
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.primaryButton),
        enabled = enabled,
        shape = RoundedCornerShape(Dimens.corner),
        contentPadding = PaddingValues(horizontal = Dimens.margin, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = OffRingTheme.colors.action,
            contentColor = OffRingTheme.colors.onAction,
        ),
    ) {
        Text(text, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.touch),
        enabled = enabled,
        shape = RoundedCornerShape(Dimens.corner),
        border = BorderStroke(1.dp, OffRingTheme.colors.action),
        contentPadding = PaddingValues(horizontal = Dimens.margin, vertical = 12.dp),
    ) {
        Text(text, textAlign = TextAlign.Center, color = OffRingTheme.colors.action)
    }
}

/** Acción de texto con superficie táctil completa. `destructive` usa el color de borrado. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    neutral: Boolean = false,
    enabled: Boolean = true,
) {
    val color = when {
        destructive -> OffRingTheme.colors.error
        neutral -> OffRingTheme.colors.textSecondary
        else -> OffRingTheme.colors.action
    }
    TextButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.touch),
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(text, textAlign = TextAlign.Center, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun OffCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.corner),
        color = OffRingTheme.colors.card,
        contentColor = OffRingTheme.colors.textPrimary,
        border = BorderStroke(1.dp, OffRingTheme.colors.border),
    ) {
        Column(Modifier.padding(Dimens.margin), verticalArrangement = Arrangement.spacedBy(Dimens.base)) { content() }
    }
}

@Composable
fun InfoCard(
    title: String?,
    body: String?,
    modifier: Modifier = Modifier,
    titleColor: Color = OffRingTheme.colors.textPrimary,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    OffCard(modifier) {
        if (!title.isNullOrBlank()) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor, modifier = Modifier.semantics { heading() })
        }
        if (!body.isNullOrBlank()) BodyText(body)
        content()
    }
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, color: Color = OffRingTheme.colors.textSecondary, textAlign: TextAlign? = null) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodyLarge, color = color, textAlign = textAlign)
}

@Composable
fun SupportText(text: String, modifier: Modifier = Modifier, color: Color = OffRingTheme.colors.textSecondary, textAlign: TextAlign? = null) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = color, textAlign = textAlign)
}

enum class BadgeKind { SHIELD, SHIELD_OFF, PAUSE, WARNING, NEUTRAL }

/** Símbolo de estado; siempre acompañado de un texto visible (RV-05). */
@Composable
fun StatusBadge(kind: BadgeKind, modifier: Modifier = Modifier) {
    val colors = OffRingTheme.colors
    val (container, tint, icon) = when (kind) {
        BadgeKind.SHIELD -> Triple(colors.selection, colors.action, R.drawable.ic_shield_check)
        BadgeKind.SHIELD_OFF -> Triple(colors.neutralContainer, colors.textSecondary, R.drawable.ic_shield_off)
        BadgeKind.PAUSE -> Triple(colors.pauseContainer, colors.pause, R.drawable.ic_pause)
        BadgeKind.WARNING -> Triple(colors.errorContainer, colors.error, R.drawable.ic_warning)
        BadgeKind.NEUTRAL -> Triple(colors.neutralContainer, colors.textSecondary, null)
    }
    Box(
        modifier.size(Dimens.statusBadge).clip(CircleShape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(56.dp))
    }
}

@Composable
fun BadgeIcon(@DrawableRes icon: Int, tint: Color, modifier: Modifier = Modifier) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = modifier.size(24.dp))
}

/** Fila que abre otra pantalla. Toda la fila es el objetivo táctil (mín. 56 dp). */
@Composable
fun NavigationRow(title: String, summary: String?, onClick: () -> Unit, modifier: Modifier = Modifier, titleColor: Color = OffRingTheme.colors.textPrimary) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(Dimens.corner),
        color = OffRingTheme.colors.card,
        border = BorderStroke(1.dp, OffRingTheme.colors.border),
    ) {
        Row(Modifier.padding(horizontal = Dimens.margin, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
                if (summary != null) SupportText(summary)
            }
            Spacer(Modifier.width(12.dp))
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = OffRingTheme.colors.textSecondary)
        }
    }
}

/** Interruptor con etiqueta: toda la fila conmuta y TalkBack lo anuncia como interruptor. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    summary: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = OffRingTheme.colors.textPrimary)
            if (summary != null) SupportText(summary)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun RadioRow(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, supporting: String? = null, filled: Boolean = false) {
    val colors = OffRingTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Dimens.corner))
            .then(if (filled) Modifier.background(if (selected) colors.selection else colors.card) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = if (filled) Dimens.margin else 0.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!filled) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            if (supporting != null) SupportText(supporting)
        }
        if (filled) RadioButton(selected = selected, onClick = null)
    }
}

/** Mensaje junto al control que lo provocó; TalkBack lo anuncia una vez (región viva educada). */
@Composable
fun FeedbackMessage(text: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) OffRingTheme.colors.error else OffRingTheme.colors.textPrimary,
        fontWeight = FontWeight.SemiBold,
    )
}

/**
 * Diálogo de confirmación. El foco inicial está en «Cancelar» (RV-18) y las acciones opuestas
 * quedan separadas (RV-09). Al cerrar, Compose devuelve el foco al control que lo abrió.
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    dismissLabel: String = stringResource(R.string.action_cancel),
) {
    val cancelFocus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OffRingTheme.colors.card,
        titleContentColor = OffRingTheme.colors.textPrimary,
        textContentColor = OffRingTheme.colors.textSecondary,
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = { Text(body, modifier = Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = Dimens.touch)) {
                Text(
                    confirmLabel,
                    color = if (destructive) OffRingTheme.colors.error else OffRingTheme.colors.action,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Dimens.touch).focusRequester(cancelFocus)) {
                Text(dismissLabel, color = OffRingTheme.colors.action, fontWeight = FontWeight.SemiBold)
            }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                runCatching { cancelFocus.requestFocus() }
            }
        },
    )
}
