package net.smsdesk.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import net.smsdesk.R
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.bottomLineIfBlack
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space

// ---------- Selectable thread row (S03, S05, S06, S17, S20) ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SelectableThreadRow(
    name: String,
    family: String,
    snippet: String,
    stamp: String,
    unread: Int,
    pinned: Boolean,
    muted: Boolean = false,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    /** False when a wrapper reads the touches itself (hold-to-swipe); the row then keeps only the a11y actions. */
    handleTouches: Boolean = true,
    /** The newest message's time: a chat that has been quiet since before July 2025 gets no trust tag. */
    lastMessageAt: Long? = null,
) {
    val c = AppTheme.colors
    val isUnread = unread > 0
    val trust = remember(family, name, snippet, lastMessageAt) { TrustText.forChat(family, name, snippet, lastMessageAt) }
    val tag = TrustText.tag(LocalContext.current.resources, trust)
    val description = buildString {
        append(name); tag?.let { append(", "); append(it) }; append(", "); append(snippet); append(", "); append(stamp)
        if (isUnread) append(", $unread unread")
        if (pinned) append(", pinned")
        if (muted) append(", muted")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) (if (c.outlined) c.accentSoft else c.surfaceTint) else Color.Transparent)
            .then(if (handleTouches) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (!handleTouches) {
                    this.onClick(label = null) { onClick(); true }
                    this.onLongClick(label = null) { onLongClick(); true }
                }
                if (selectionMode) { this.selected = selected; this.stateDescription = if (selected) "selected" else "not selected" }
            },
    ) {
        Row(
            Modifier.fillMaxWidth().height(Size.row).padding(horizontal = Size.gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(name, family, selected = selected, flagged = trust.level == net.smsdesk.domain.SenderTrust.Level.RED || trust.level == net.smsdesk.domain.SenderTrust.Level.AMBER)
            Spacer(Modifier.width(Space.sm))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = AppType.md, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (tag != null) {
                        Spacer(Modifier.width(Space.xs))
                        TrustTag(trust)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(snippet, style = AppType.base, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (isUnread) c.text else c.textMuted)
            }
            Spacer(Modifier.width(Space.sm))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (muted) {
                        Icon(Icons.Default.NotificationsOff, contentDescription = null, tint = c.iconMuted, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                    }
                    if (pinned) {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = c.iconMuted, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                    }
                    Text(stamp, style = AppType.sm, color = if (isUnread) c.accent else c.textMuted)
                }
                if (isUnread) {
                    Spacer(Modifier.height(Space.xs))
                    UnreadBadge(unread)
                }
            }
        }
        HorizontalDivider(color = c.border, thickness = 1.dp, modifier = Modifier.padding(start = Size.gutter + Size.avatar + Space.sm))
    }
}

/** A starred message or a search hit: sender on top, the message under it, date on the right. */
@Composable
fun MessageHitRow(name: String, family: String, body: String, stamp: String, outgoing: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth().heightIn(min = Size.row).padding(horizontal = Size.gutter, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
            Avatar(name, family)
            Spacer(Modifier.width(Space.sm))
            Column(Modifier.weight(1f)) {
                Text(if (outgoing) "${stringRes(R.string.me)} → $name" else name, style = AppType.md, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(body, style = AppType.base, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(Space.sm))
            Text(stamp, style = AppType.sm, color = c.textMuted)
        }
        HorizontalDivider(color = c.border, thickness = 1.dp, modifier = Modifier.padding(start = Size.gutter + Size.avatar + Space.sm))
    }
}

// ---------- Contextual selection bar (S16, S17) ----------

@Composable
fun SelectionHeader(count: Int, onClose: () -> Unit, actions: @Composable () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().background(c.surfaceTint).bottomLineIfBlack().statusBarsPadding().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(Size.touch)) {
            Icon(Icons.Default.Close, contentDescription = stringRes(R.string.action_close), tint = c.text)
        }
        Text(
            stringRes(R.string.selected_count).format(count),
            style = AppType.lg, color = c.text,
            modifier = Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite },
        )
        actions()
    }
}

// ---------- Settings rows (S07, S10) ----------

@Composable
fun SettingsSection(title: String) {
    Text(
        title, style = AppType.sm, color = AppTheme.colors.accentLink, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = Size.gutter, end = Size.gutter, top = Space.xl, bottom = Space.xs).semantics { heading() },
    )
}

@Composable
fun SettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    chevron: Boolean = true,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).semantics(mergeDescendants = true) {}) {
        BoxWithConstraints { val valueMax = maxWidth * 0.4f; Row(
            Modifier.fillMaxWidth().heightIn(min = Size.settingsRow).padding(horizontal = Size.gutter, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (danger) c.danger else c.iconMuted, modifier = Modifier.size(Size.iconSm))
                Spacer(Modifier.width(Space.lg))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = AppType.base, color = if (danger) c.danger else c.text, fontWeight = FontWeight.Medium)
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, style = AppType.sm, color = if (danger) c.danger else c.textMuted)
                }
            }
            if (value != null) {
                Spacer(Modifier.width(Space.sm))
                // Capped, so a long value can never squeeze the title into a word per line.
                Text(value, style = AppType.sm, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = valueMax))
            }
            if (chevron) {
                Spacer(Modifier.width(Space.xs))
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.iconMuted)
            }
        } }
        HorizontalDivider(color = c.border, thickness = 1.dp, modifier = Modifier.padding(start = if (icon != null) Size.gutter + Size.iconSm + Space.lg else Size.gutter))
    }
}

@Composable
fun SettingsToggleRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = AppTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .semantics(mergeDescendants = true) { stateDescription = if (checked) "On" else "Off" },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Size.settingsRow).padding(horizontal = Size.gutter, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = AppType.base, color = c.text, fontWeight = FontWeight.Medium)
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, style = AppType.sm, color = c.textMuted)
                }
            }
            Spacer(Modifier.width(Space.sm))
            Switch(
                checked = checked, onCheckedChange = null, enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = c.onAccent, checkedTrackColor = c.accent,
                    uncheckedThumbColor = c.borderInput, uncheckedTrackColor = c.surface, uncheckedBorderColor = c.borderInput,
                ),
            )
        }
        HorizontalDivider(color = c.border, thickness = 1.dp, modifier = Modifier.padding(start = Size.gutter))
    }
}

@Composable
fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().height(Size.settingsRow)
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = AppType.base, color = c.text, modifier = Modifier.weight(1f).padding(start = Space.lg))
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.borderInput))
    }
}

// ---------- Reminder card (S04) ----------

@Composable
fun ReminderCard(
    title: String,
    subtitle: String?,
    amount: String?,
    dateLine: String?,
    dateTone: DateTone,
    actionLabel: String?,
    type: String = "bill",
    history: Boolean = false,
    /** A bill or trip the user asked to be reminded of again: when. */
    againLine: String? = null,
    onAction: () -> Unit,
    onDone: () -> Unit,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val dateColor = when (dateTone) { DateTone.Today -> c.accent; DateTone.Overdue -> c.danger; DateTone.Normal -> c.textMuted }
    val icon = when (type) {
        "order" -> Icons.Default.LocalShipping; "appointment" -> Icons.Default.MedicalServices; "event" -> Icons.Default.ConfirmationNumber
        "travel" -> Icons.Default.Flight; "custom" -> Icons.Default.Alarm; else -> Icons.Default.Receipt
    }
    // 0.4.4 (Harsh: the cards were huge and a button label wrapped): one line per label, the date and amount on
    // the right, the buttons in a short row under the text, about half the old height.
    Column(Modifier.fillMaxWidth().background(c.bg).clickable(onClick = onClick).semantics(mergeDescendants = true) {}.testTag("reminder-card")) {
        Row(Modifier.fillMaxWidth().padding(start = Size.gutter, end = Size.gutter, top = Space.md, bottom = if (history) Space.md else 0.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = c.iconMuted, modifier = Modifier.padding(top = 2.dp).size(Size.iconSm))
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = AppType.base, fontWeight = FontWeight.Medium, color = if (history) c.textMuted else c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = AppType.sm, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (againLine != null) {
                    Text(againLine, style = AppType.sm, color = c.accentLink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (dateLine != null || amount != null) {
                Spacer(Modifier.width(Space.sm))
                Column(horizontalAlignment = Alignment.End) {
                    if (dateLine != null) {
                        Text(dateLine, style = AppType.sm, color = dateColor, fontWeight = if (dateTone == DateTone.Normal) FontWeight.Normal else FontWeight.Medium, maxLines = 1)
                    }
                    if (amount != null) {
                        Text(amount, style = AppType.base, fontWeight = FontWeight.Medium, color = if (history) c.textMuted else c.text, maxLines = 1)
                    }
                }
            }
        }
        if (!history) {
            Row(
                Modifier.fillMaxWidth().padding(start = Size.gutter + Size.iconSm + Space.md, end = Size.gutter),
                horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically,
            ) {
                val compact = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.md, vertical = 0.dp)
                if (actionLabel != null) {
                    OutlinedButton(
                        onClick = onAction, border = BorderStroke(1.dp, c.accent), contentPadding = compact,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent), shape = RoundedCornerShape(50),
                        modifier = Modifier.height(32.dp),
                    ) { Text(actionLabel, style = AppType.sm, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                }
                TextButton(onClick = onDone, contentPadding = compact, modifier = Modifier.height(32.dp)) {
                    Text(stringRes(R.string.action_done), style = AppType.sm, fontWeight = FontWeight.Medium, color = c.accent, maxLines = 1, softWrap = false)
                }
            }
        }
        HorizontalDivider(color = c.border, thickness = 1.dp, modifier = Modifier.padding(horizontal = Size.gutter))
    }
}

enum class DateTone { Normal, Today, Overdue }

// ---------- Search field (S20) ----------

@Composable
fun SearchHeader(query: String, onQueryChange: (String) -> Unit, onBack: () -> Unit, focusRequester: FocusRequester) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().background(c.surfaceTint).statusBarsPadding().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Size.touch)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringRes(R.string.action_back), tint = c.text)
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            placeholder = { Text(stringRes(R.string.hint_search), style = AppType.base, color = c.textMuted) },
            singleLine = true,
            textStyle = AppType.base.copy(color = c.text),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text,
            ),
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(Size.touch)) {
                Icon(Icons.Default.Close, contentDescription = stringRes(R.string.action_clear), tint = c.text)
            }
        }
    }
}

/** A small star glyph for starred bubbles. */
@Composable
fun StarMark() {
    Icon(Icons.Default.Star, contentDescription = stringRes(R.string.action_star), tint = AppTheme.colors.warning, modifier = Modifier.size(14.dp))
}

@Composable
fun BoxDivider() { Box(Modifier.fillMaxWidth().height(1.dp).background(AppTheme.colors.border)) }


// ---------- Quick reply strip (S15) ----------

@Composable
fun QuickReplyStrip(replies: List<String>, onSend: (String) -> Unit, onMore: () -> Unit, onHide: () -> Unit) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().background(c.surfaceComposer)) {
        Row(Modifier.fillMaxWidth().padding(start = Size.gutter, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(stringRes(R.string.quick_replies_title), style = AppType.sm, color = c.accent, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            IconButton(onClick = onHide, modifier = Modifier.size(Size.touch)) {
                Icon(Icons.Default.Close, contentDescription = stringRes(R.string.action_hide_quick_replies), tint = c.iconMuted)
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Size.gutter, end = Size.gutter, bottom = Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            replies.forEach { text ->
                OutlinedButton(onClick = { onSend(text) }, border = BorderStroke(1.dp, c.border), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textSecondary), shape = RoundedCornerShape(50), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.md, vertical = Space.xs)) {
                    Text(text, style = AppType.sm, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            TextButton(onClick = onMore) { Text(stringRes(R.string.action_more_replies), style = AppType.sm, color = c.accent) }
        }
    }
}
