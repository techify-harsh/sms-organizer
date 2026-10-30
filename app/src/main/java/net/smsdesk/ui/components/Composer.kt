package net.smsdesk.ui.components

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import net.smsdesk.R
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.outlineIfBlack
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space

@Composable
fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    sendDescription: String,
    enabled: Boolean = true,
    onSchedule: (() -> Unit)? = null,
    scheduledAt: Long? = null,
    onClearSchedule: (() -> Unit)? = null,
    onAttach: (() -> Unit)? = null,
    simLabel: String? = null,
    simDescription: String? = null,
    onSwitchSim: (() -> Unit)? = null,
    /** Focus the field and bring the keyboard up once, on open (the notification's Text button). */
    autoFocus: Boolean = false,
) {
    val c = AppTheme.colors
    val canSend = enabled && value.isNotBlank()
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    var focusedOnce by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    androidx.compose.runtime.LaunchedEffect(autoFocus) {
        if (autoFocus && !focusedOnce) { focusedOnce = true; focus.requestFocus(); keyboard?.show() }
    }
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().background(c.surfaceComposer).navigationBarsPadding().imePadding()) {
    if (scheduledAt != null) {
        Row(Modifier.fillMaxWidth().padding(start = Size.gutter, end = Space.xs, top = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = c.accent, modifier = Modifier.size(Size.iconSm))
            Spacer(Modifier.width(Space.xs))
            Text(stringRes(R.string.scheduled_for).format(net.smsdesk.ui.TimeText.dateTime(scheduledAt)), style = AppType.sm, color = c.accent, modifier = Modifier.weight(1f))
            IconButton(onClick = { onClearSchedule?.invoke() }, modifier = Modifier.size(Size.touch)) {
                Icon(Icons.Default.Close, contentDescription = stringRes(R.string.action_cancel_scheduled), tint = c.iconMuted)
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.sm, vertical = Space.sm),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (onAttach != null) {
            IconButton(onClick = onAttach, modifier = Modifier.size(Size.touch)) {
                Icon(Icons.Default.ContactPage, contentDescription = stringRes(R.string.action_attach_contact), tint = c.iconMuted)
            }
        }
        if (onSchedule != null) {
            IconButton(onClick = onSchedule, modifier = Modifier.size(Size.touch)) {
                Icon(Icons.Default.Schedule, contentDescription = stringRes(R.string.action_schedule), tint = if (scheduledAt != null) c.accent else c.iconMuted)
            }
        }
        // Fix #6: on a dual-SIM phone, which SIM this goes out on; a tap switches.
        if (simLabel != null && onSwitchSim != null) {
            androidx.compose.material3.TextButton(
                onClick = onSwitchSim,
                modifier = Modifier.heightIn(min = Size.touch).semantics { contentDescription = simDescription ?: simLabel },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.xs),
            ) { Text(simLabel, style = AppType.sm, color = c.accent) }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).heightIn(min = Size.composer).focusRequester(focus),
            placeholder = { Text(stringRes(R.string.hint_message), style = AppType.base, color = c.textMuted) },
            textStyle = AppType.base.copy(color = c.text),
            shape = RoundedCornerShape(50),
            maxLines = 6,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.accent, unfocusedBorderColor = c.borderInput,
                focusedContainerColor = c.bg, unfocusedContainerColor = c.bg,
                cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text,
            ),
        )
        Spacer(Modifier.width(Space.sm))
        Box(
            Modifier
                .size(Size.touch)
                .padding(4.dp)
                // Complete black: an empty field's send button is an outline, so a filled white one always means "ready".
                .background(if (canSend) c.accent else if (c.outlined) c.bg else c.border, CircleShape)
                .let { if (!canSend) it.outlineIfBlack(CircleShape) else it },
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = onSend, enabled = canSend, modifier = Modifier.size(Size.button)) {
                Icon(if (scheduledAt != null) Icons.Default.Schedule else Icons.AutoMirrored.Filled.Send, contentDescription = sendDescription, tint = if (!canSend && c.outlined) c.iconMuted else c.onAccent)
            }
        }
    }
    }
}
