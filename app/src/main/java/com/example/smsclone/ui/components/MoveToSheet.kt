package com.example.smsclone.ui.components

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
import com.example.smsclone.R
import com.example.smsclone.data.db.Category
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType
import com.example.smsclone.ui.theme.Space

/** S19: pick one of the other categories, choose whether future messages follow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveToSheet(
    count: Int,
    currentCategory: String?,
    onDismiss: () -> Unit,
    onMove: (category: String, moveFuture: Boolean) -> Unit,
) {
    val c = AppTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = Category.ALL.filter { it != currentCategory }
    var chosen by remember { mutableStateOf(options.first()) }
    var moveFuture by remember { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.bg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg).navigationBarsPadding()) {
            Text(
                if (count == 1) stringResource(R.string.move_title_one) else stringResource(R.string.move_title).format(count),
                style = AppType.lg, color = c.text, modifier = Modifier.padding(bottom = Space.sm).semantics { heading() },
            )
            Column(Modifier.selectableGroup()) {
                options.forEach { cat ->
                    RadioRow(label = categoryLabel(cat), selected = chosen == cat, onSelect = { chosen = cat })
                }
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
