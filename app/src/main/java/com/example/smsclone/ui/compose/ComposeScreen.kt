package com.example.smsclone.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.smsclone.Graph
import com.example.smsclone.R
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.components.Composer
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.SubHeader
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType
import com.example.smsclone.ui.theme.Size
import com.example.smsclone.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun ComposeScreen(
    initialTo: String,
    initialBody: String,
    onBack: () -> Unit,
    onSent: (family: String) -> Unit,
) {
    val c = AppTheme.colors
    var to by remember { mutableStateOf(initialTo) }
    var body by remember { mutableStateOf(initialBody) }
    val valid = to.filter { it.isDigit() }.length >= 3

    Scaffold(
        containerColor = c.bg,
        topBar = { SubHeader(stringResource(R.string.title_new_message), onBack = onBack) },
        bottomBar = {
            Composer(
                value = body,
                onValueChange = { body = it },
                enabled = valid,
                sendDescription = stringResource(R.string.action_send),
                onSend = {
                    val address = SenderNormalizer.e164(to)
                    val family = SenderNormalizer.normalize(address).family
                    val text = body
                    Graph.scope.launch(Dispatchers.IO) { Graph.sender.send(address, text) }
                    onSent(family)
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Size.gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.label_to), style = AppType.base, color = c.textMuted)
                Spacer(Modifier.width(Space.md))
                TextField(
                    value = to,
                    onValueChange = { to = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.hint_recipient), color = c.textMuted) },
                    singleLine = true,
                    textStyle = AppType.base.copy(color = c.text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text,
                    ),
                )
            }
            HorizontalDivider(color = c.border, thickness = 1.dp)
            EmptyState(stringResource(R.string.empty_conversation), Modifier.fillMaxSize())
        }
    }
}
