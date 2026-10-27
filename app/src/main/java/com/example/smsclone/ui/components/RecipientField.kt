package com.example.smsclone.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.example.smsclone.R
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.domain.ContactResolver
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType
import com.example.smsclone.ui.theme.Size
import com.example.smsclone.ui.theme.Space

/** One chosen recipient: a contact (name and number) or a typed number (name null). */
data class Recipient(val name: String?, val e164: String) {
    val label: String get() = name ?: SenderNormalizer.displayPhone(e164)
}

/**
 * The To field of S22: chips for chosen recipients, then a text field that searches contacts as you type.
 * Combobox semantics on the field (role DropdownList, state says whether suggestions are open); the suggestions
 * render separately through [RecipientSuggestions] so the screen decides where the list goes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipientField(
    recipients: List<Recipient>,
    query: String,
    onQueryChange: (String) -> Unit,
    suggestionsOpen: Boolean,
    invalid: Boolean,
    onCommit: () -> Unit,
    onRemove: (Recipient) -> Unit,
) {
    val c = AppTheme.colors
    val toLabel = stringRes(R.string.label_to)
    val openState = stringRes(R.string.state_suggestions_open)
    val closedState = stringRes(R.string.state_suggestions_closed)
    val errorText = stringRes(R.string.error_recipient_invalid)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Size.gutter), verticalAlignment = Alignment.CenterVertically) {
            Text(toLabel, style = AppType.base, color = c.textMuted)
            Spacer(Modifier.width(Space.md))
            FlowRow(
                Modifier.weight(1f).padding(vertical = Space.xs),
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.Center,
            ) {
                recipients.forEach { RecipientChip(it, onRemove = { onRemove(it) }, modifier = Modifier.align(Alignment.CenterVertically)) }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(min = Size.recipientInputMin)
                        .heightIn(min = Size.touch)
                        .semantics {
                            role = Role.DropdownList
                            contentDescription = toLabel
                            stateDescription = if (suggestionsOpen) openState else closedState
                            if (invalid) error(errorText)
                        },
                    singleLine = true,
                    textStyle = AppType.base.copy(color = c.text),
                    cursorBrush = SolidColor(if (invalid) c.danger else c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onCommit() }),
                    decorationBox = { inner ->
                        Box(Modifier.heightIn(min = Size.touch), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty() && recipients.isEmpty()) Text(stringRes(R.string.hint_recipient), style = AppType.base, color = c.textMuted)
                            inner()
                        }
                    },
                )
            }
        }
        if (invalid) {
            Text(
                stringRes(R.string.error_recipient_invalid),
                style = AppType.sm, color = c.danger,
                modifier = Modifier
                    .padding(start = Size.gutter, end = Size.gutter, bottom = Space.sm)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        HorizontalDivider(color = c.border, thickness = Size.hairline)
    }
}

@Composable
fun RecipientChip(recipient: Recipient, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val removeLabel = stringRes(R.string.action_remove_recipient).format(recipient.label)
    Surface(shape = RoundedCornerShape(50), color = c.accentSoft, modifier = modifier.height(Size.recipientChip)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Space.md, end = Space.xs)) {
            Text(recipient.label, style = AppType.sm, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(Space.xs))
            Box(
                Modifier
                    .size(Size.recipientRemove)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove)
                    .semantics { role = Role.Button; contentDescription = removeLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, contentDescription = null, tint = c.iconMuted, modifier = Modifier.size(Size.iconSm))
            }
        }
    }
}

/** The open half of the combobox: matching contacts as a list, one row per number. */
@Composable
fun RecipientSuggestions(matches: List<ContactResolver.Match>, onPick: (ContactResolver.Match) -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    LazyColumn(modifier) {
        items(matches, key = { it.e164 }) { m ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = { onPick(m) })
                    .semantics(mergeDescendants = true) {}
                    .padding(horizontal = Size.gutter, vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(m.name, m.e164)
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = AppType.base, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(SenderNormalizer.displayPhone(m.e164), style = AppType.sm, color = c.textMuted)
                }
            }
        }
    }
}
