package net.smsdesk.ui.conversation

import androidx.compose.material3.AlertDialogDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.domain.ContactResolver
import net.smsdesk.domain.VCard
import net.smsdesk.ui.components.Avatar
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * S15 Attach contact: search the phone's contacts, pick one, and its vCard text goes into the composer for the user
 * to send (or edit). One row per person; every number found for that name goes on the card.
 */
@Composable
fun AttachContactDialog(onPick: (card: String) -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    var query by remember { mutableStateOf("") }
    var people by remember { mutableStateOf(emptyList<Pair<String, List<ContactResolver.Match>>>()) }

    LaunchedEffect(query, allowed) {
        if (!allowed || query.isBlank()) { people = emptyList(); return@LaunchedEffect }
        delay(120)
        val found = withContext(Dispatchers.IO) { Graph.contacts.search(query, limit = 24) }
        people = found.groupBy { it.name }.toList().take(8)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
        title = { Text(stringResource(R.string.attach_title), style = AppType.lg, color = c.text) },
        text = {
            Column {
                if (!allowed) {
                    Text(stringResource(R.string.attach_permission), style = AppType.base, color = c.text)
                    TextButton(onClick = { ask.launch(Manifest.permission.READ_CONTACTS) }) {
                        Text(stringResource(R.string.action_fix), color = c.accent, style = AppType.base)
                    }
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.attach_search), style = AppType.base, color = c.textMuted) },
                        textStyle = AppType.base.copy(color = c.text),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.borderInput, cursorColor = c.accent),
                    )
                    if (query.isNotBlank() && people.isEmpty()) {
                        Text(stringResource(R.string.attach_empty), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(top = Space.md))
                    }
                    people.forEach { (name, numbers) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(VCard.build(name, numbers.map { it.e164 })) }
                                .semantics(mergeDescendants = true) {}
                                .padding(vertical = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(name, numbers.first().e164)
                            Spacer(Modifier.width(Space.md))
                            Column(Modifier.weight(1f)) {
                                Text(name, style = AppType.base, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(numbers.joinToString(", ") { SenderNormalizer.displayPhone(it.e164) }, style = AppType.sm, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Text(stringResource(R.string.attach_note), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(top = Space.md))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent, style = AppType.base) } },
    )
}
