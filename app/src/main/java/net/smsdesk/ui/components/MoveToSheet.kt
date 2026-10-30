package net.smsdesk.ui.components

import androidx.compose.material3.BottomSheetDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.selectableGroup
import net.smsdesk.R
import net.smsdesk.data.db.Category
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.domain.Classifier
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Space

/**
 * S19: pick one of the other categories, choose whether future messages follow. Transactions is left out when none of
 * [families] has an operator code; when the caller does not say ([families] null), it carries a hint instead, and
 * ThreadActions.move skips those chats.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveToSheet(
    count: Int,
    currentCategory: String?,
    onDismiss: () -> Unit,
    families: List<String>? = null,
    onMove: (category: String, moveFuture: Boolean) -> Unit,
) {
    val c = AppTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val closed = families != null && families.none { Classifier.allowed(Category.FINANCE, SenderNormalizer.normalize(it)) }
    val options = Category.ALL.filter { it != currentCategory && !(closed && it == Category.FINANCE) }
    var chosen by remember { mutableStateOf(options.first()) }
    var moveFuture by remember { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.bg, modifier = Modifier.outlineIfBlack(BottomSheetDefaults.ExpandedShape)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg).navigationBarsPadding()) {
            Text(
                if (count == 1) stringResource(R.string.move_title_one) else stringResource(R.string.move_title).format(count),
                style = AppType.lg, color = c.text, modifier = Modifier.padding(bottom = Space.sm).semantics { heading() },
            )
            Column(Modifier.selectableGroup()) {
                options.forEach { cat ->
                    RadioRow(label = categoryLabel(cat), selected = chosen == cat, onSelect = { chosen = cat })
                    if (cat == Category.FINANCE && families == null) {
                        Text(stringResource(R.string.move_no_transactions), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(start = Space.xl))
                    }
                }
                if (closed) Text(stringResource(R.string.why_no_transactions), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(top = Space.xs))
            }
            Spacer(Modifier.height(Space.sm))
            SettingsToggleRow(
                title = stringResource(R.string.move_future),
                subtitle = stringResource(R.string.move_future_hint),
                checked = moveFuture,
                onChange = { moveFuture = it },
            )
            Row(Modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), style = AppType.base, color = c.accent) }
                Spacer(Modifier.padding(Space.xs))
                Button(onClick = { onMove(chosen, moveFuture) }, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
                    Text(stringResource(R.string.action_move), style = AppType.base)
                }
            }
        }
    }
}

@Composable
fun categoryLabel(category: String): String = when (category) {
    Category.PERSONAL -> stringResource(R.string.tab_personal)
    Category.FINANCE -> stringResource(R.string.tab_finance)
    Category.TRANSACTIONS -> stringResource(R.string.tab_transactions)
    else -> stringResource(R.string.tab_promotions)
}
