package net.smsdesk.ui.components

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.smsdesk.R
import net.smsdesk.data.db.DeliveryStatus
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.bottomLineIfBlack
import net.smsdesk.ui.theme.outlineIfBlack
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space

// ---------- Header ----------

@Composable
fun HomeHeader(title: String, actions: @Composable RowScopeActions.() -> Unit = {}) {
    val c = AppTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(c.surfaceTint, c.bg)))
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = Size.gutter, end = Space.xs, top = Space.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = AppType.display, color = c.text, modifier = Modifier.weight(1f).semantics { heading() })
            RowScopeActions.actions()
        }
    }
}

object RowScopeActions

@Composable
fun SubHeader(title: String, onBack: () -> Unit, leading: (@Composable () -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    val c = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.surfaceTint)
            .bottomLineIfBlack()
            .statusBarsPadding()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Size.touch)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringRes(R.string.action_back), tint = c.text)
        }
        leading?.let { it(); Spacer(Modifier.width(Space.sm)) }
        Text(
            title, style = if (leading == null) AppType.xl else AppType.lg, color = c.text,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

@Composable
fun HeaderIcon(icon: ImageVector, description: String, tint: androidx.compose.ui.graphics.Color? = null, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(Size.touch)) {
        Icon(icon, contentDescription = description, tint = tint ?: AppTheme.colors.text)
    }
}

// ---------- Chips ----------

data class ChipItem(val key: String, val label: String, val unread: Boolean = false)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CategoryChipRow(items: List<ChipItem>, selected: String, onSelect: (String) -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Size.gutter, vertical = Space.md),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        items.forEach { item ->
            val isSelected = item.key == selected
            // Five chips overflow a phone's width ("Transactions" is long): keep the chosen one on screen, tap or swipe.
            val bring = androidx.compose.runtime.remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
            androidx.compose.runtime.LaunchedEffect(isSelected) { if (isSelected) bring.bringIntoView() }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isSelected) c.accent else c.bg,
                border = if (isSelected) null else BorderStroke(1.dp, c.border),
                modifier = Modifier
                    .height(Size.chip)
                    .bringIntoViewRequester(bring)
                    .semantics { this.role = Role.Tab; this.selected = isSelected }
                    .clickable { onSelect(item.key) },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = Space.lg)) {
                    Text(
                        item.label, style = AppType.base,
                        fontWeight = if (isSelected) (if (c.outlined) FontWeight.Bold else FontWeight.Medium) else FontWeight.Normal,
                        color = if (isSelected) c.onAccent else c.textSecondary,
                    )
                    if (item.unread) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp)
                                .size(6.dp)
                                .background(c.danger, CircleShape)
                                .semantics { contentDescription = "unread" },
                        )
                    }
                }
            }
        }
    }
}

// ---------- Avatar and badge ----------

/**
 * A person's circle in a list: a saved contact's photo when they have one (the same photo as the chat header), else
 * the initial on a colour from the name. [flagged] (a red or amber sender) keeps the initial, never a photo.
 */
@Composable
fun Avatar(name: String, family: String, selected: Boolean = false, size: androidx.compose.ui.unit.Dp = Size.avatar, flagged: Boolean = false) {
    val c = AppTheme.colors
    val bg = if (selected) c.accent else c.avatars[(family.hashCode() and 0x7fffffff) % c.avatars.size]
    val photo = rememberContactPhoto(family, size, enabled = !selected && !flagged)
    Box(Modifier.size(size).background(bg, CircleShape).outlineIfBlack(CircleShape), contentAlignment = Alignment.Center) {
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = null, tint = c.onAccent)
        } else if (photo != null) {
            androidx.compose.foundation.Image(photo, contentDescription = null, modifier = Modifier.size(size).clip(CircleShape).testTag("avatar-photo"))
        } else {
            val first = name.firstOrNull { it.isLetterOrDigit() }
            val letter = if (first == null || first.isDigit()) "#" else first.uppercaseChar().toString()
            Text(letter, style = AppType.md, color = c.avatarText)
        }
    }
}

/**
 * The picture at the top of a chat, the same one its notifications carry ([net.smsdesk.notify.SenderImage]): a
 * contact's photo or initial, the SMS Desk logo for anyone else, a warning for a flagged sender. Drawn by the app,
 * not by the system, in every theme; Black adds its white outline.
 */
@Composable
fun SenderAvatar(family: String, name: String, trust: net.smsdesk.domain.SenderTrust.Level, loaded: Boolean, size: androidx.compose.ui.unit.Dp = Size.avatar) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
    val image by androidx.compose.runtime.produceState<Pair<androidx.compose.ui.graphics.ImageBitmap, net.smsdesk.notify.SenderImage.Kind>?>(null, family, name, trust, loaded) {
        if (!loaded) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val choice = net.smsdesk.notify.SenderImage.choose(family, name, trust, otp = false, contacts = net.smsdesk.Graph.contacts)
            net.smsdesk.notify.SenderImage.bitmap(context, choice, px).asImageBitmap() to choice.kind
        }
    }
    val label = when (image?.second) {
        null -> null
        net.smsdesk.notify.SenderImage.Kind.PHOTO, net.smsdesk.notify.SenderImage.Kind.INITIAL -> stringRes(R.string.sender_image_photo).format(name)
        net.smsdesk.notify.SenderImage.Kind.LOGO -> stringRes(R.string.sender_image_logo)
        else -> stringRes(R.string.sender_image_warning)
    }
    Box(
        Modifier.size(size).clip(CircleShape).outlineIfBlack(CircleShape)
            .semantics { if (label != null) contentDescription = label }
            .testTag("sender-avatar"),
    ) {
        image?.let { androidx.compose.foundation.Image(it.first, contentDescription = null, modifier = Modifier.size(size)) }
    }
}

@Composable
fun UnreadBadge(count: Int) {
    val c = AppTheme.colors
    Box(
        Modifier
            .height(Size.badge)
            .widthIn(min = Size.badge)
            .background(c.accent, CircleShape)
            .padding(horizontal = Space.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 99) "99+" else count.toString(), style = AppType.xs, color = c.onAccent)
    }
}

// ---------- Thread row ----------

@Composable
fun ThreadRow(
    name: String,
    family: String,
    snippet: String,
    stamp: String,
    unread: Int,
    pinned: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val c = AppTheme.colors
    val isUnread = unread > 0
    val description = buildString {
        append(name); append(", "); append(snippet); append(", "); append(stamp)
        if (isUnread) append(", $unread unread")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(Size.row)
                .padding(horizontal = Size.gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(name, family)
            Spacer(Modifier.width(Space.sm))
            Column(Modifier.weight(1f)) {
                Text(name, style = AppType.md, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    snippet, style = AppType.base, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (isUnread) c.text else c.textMuted,
                )
            }
            Spacer(Modifier.width(Space.sm))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pinned) {
                        Icon(Icons.Default.PushPin, contentDescription = "pinned", tint = c.iconMuted, modifier = Modifier.size(14.dp))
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

// ---------- Empty state ----------

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Box(modifier.fillMaxWidth().background(c.bgEmpty), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(Space.xxxl)) {
            // Our own mark: three stacked rounded bars, the sort of thing an inbox sorts.
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm), horizontalAlignment = Alignment.Start) {
                listOf(96.dp, 72.dp, 48.dp).forEachIndexed { i, w ->
                    Box(Modifier.width(w).height(14.dp).background(c.avatars[(i + 2) % c.avatars.size], RoundedCornerShape(50)))
                }
            }
            Spacer(Modifier.height(Space.xxl))
            Text(text, style = AppType.base, color = c.textMuted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

// ---------- Banner ----------

@Composable
fun Banner(
    text: String,
    actionLabel: String,
    danger: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    onAction: () -> Unit,
) {
    val c = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (danger) c.danger.copy(alpha = 0.12f) else c.surfaceTint)
            .outlineIfBlack(androidx.compose.ui.graphics.RectangleShape)
            .padding(start = Size.gutter, end = Space.xs, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = AppType.sm, color = c.text, modifier = Modifier.weight(1f))
        if (secondaryLabel != null && onSecondary != null) {
            TextButton(onClick = onSecondary) { Text(secondaryLabel, style = AppType.sm, color = c.textMuted) }
        }
        TextButton(onClick = onAction) { Text(actionLabel, style = AppType.sm, color = if (danger) c.danger else c.accent, fontWeight = FontWeight.Medium) }
    }
}

// ---------- Message bubble ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    body: String,
    stamp: String,
    outgoing: Boolean,
    failed: Boolean = false,
    pending: Boolean = false,
    delivery: String? = null,
    otpCode: String? = null,
    starred: Boolean = false,
    selected: Boolean = false,
    highlighted: Boolean = false,
    onCopyCode: ((String) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(
        topStart = 16.dp, topEnd = 16.dp,
        bottomStart = if (outgoing) 16.dp else 4.dp, bottomEnd = if (outgoing) 4.dp else 16.dp,
    )
    val rowTint by androidx.compose.animation.animateColorAsState(
        when {
            selected -> if (c.outlined) c.accentSoft else c.surfaceTint
            highlighted -> c.accent.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        label = "bubble-row",
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(rowTint)
            .padding(horizontal = Size.gutter, vertical = Space.xs),
        horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
    ) {
        Column(
            Modifier
                .fillMaxWidth(Size.bubbleMaxWidthFraction)
                .let { if (failed) it.border(1.dp, c.danger, shape) else if (selected) it.border(2.dp, c.accent, shape) else it.outlineIfBlack(shape) }
                .clip(shape)
                .background(if (outgoing) c.accentSoft else c.surface)
                .let {
                    when {
                        failed && onRetry != null -> it.clickable(onClick = onRetry)
                        onLongClick != null -> it.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick)
                        else -> it
                    }
                }
                .semantics(mergeDescendants = true) { if (selected) this.selected = true },
        ) {
            Text(body, style = AppType.base, color = c.text, modifier = Modifier.padding(horizontal = Space.md, vertical = 10.dp))
            if (otpCode != null && onCopyCode != null) {
                // Harsh's call: a band across the foot of the bubble, a shade of the bubble's own colour, the code centred and big enough to hit.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.text.copy(alpha = 0.07f))
                        .clickable { onCopyCode(otpCode) }
                        .heightIn(min = Size.touch)
                        .semantics(mergeDescendants = true) { contentDescription = "Copy OTP ${otpCode.toCharArray().joinToString(" ")}" },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = c.accent, modifier = Modifier.size(Size.iconSm))
                    Spacer(Modifier.width(Space.sm))
                    Text(stringRes(R.string.action_copy_otp).format(otpCode), style = AppType.md, color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        // In line with the text inside the bubble, not its edge.
        Row(Modifier.padding(horizontal = Space.md).testTag("bubble-stamp"), verticalAlignment = Alignment.CenterVertically) {
            if (starred) { StarMark(); Spacer(Modifier.width(Space.xs)) }
            val notDelivered = delivery == DeliveryStatus.FAILED
            Text(
                when {
                    failed -> stringRes(R.string.status_failed)
                    pending -> stringRes(R.string.status_sending)
                    delivery == DeliveryStatus.DELIVERED -> stringRes(R.string.status_delivered).format(stamp)
                    notDelivered -> stringRes(R.string.status_not_delivered).format(stamp)
                    else -> stamp
                },
                style = AppType.sm, color = if (failed || notDelivered) c.danger else c.textMuted,
            )
        }
    }
}

@Composable
fun DateSeparator(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = Space.lg), contentAlignment = Alignment.Center) {
        Text(label, style = AppType.xs, color = AppTheme.colors.textMuted, modifier = Modifier.semantics { heading() })
    }
}

@Composable
fun stringRes(id: Int): String = androidx.compose.ui.res.stringResource(id)

@Composable
fun ColorSwatch(name: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Space.xs)) {
        Box(Modifier.size(28.dp).background(color, RoundedCornerShape(8.dp)).border(1.dp, AppTheme.colors.border, RoundedCornerShape(8.dp)))
        Spacer(Modifier.width(Space.sm))
        Text(name, style = AppType.sm, color = AppTheme.colors.textMuted)
    }
}
