package net.smsdesk.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.smsdesk.R
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space

private const val PITCH_PAGES = 3

/** S02 then S02b: two pages in our own words, then the backup check. Skip on a pitch page goes straight to the check. */
@Composable
fun FirstRunFlow(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    if (page >= PITCH_PAGES) {
        FirstRunRestoreScreen(onDone)
        return
    }
    BackHandler(enabled = page > 0) { page-- }
    PitchPage(
        page = page,
        onNext = { page++ },
        onBack = { page-- },
        onSkip = { page = PITCH_PAGES },
    )
}

@Composable
private fun PitchPage(page: Int, onNext: () -> Unit, onBack: () -> Unit, onSkip: () -> Unit) {
    val c = AppTheme.colors
    // The three pillars: who sent it, where it stays, what it says about your money.
    val (title, body) = when (page) {
        0 -> R.string.pitch_one_title to R.string.pitch_one_body
        1 -> R.string.pitch_two_title to R.string.pitch_two_body
        else -> R.string.pitch_three_title to R.string.pitch_three_body
    }
    val pageLabel = stringResource(R.string.pitch_page, page + 1, PITCH_PAGES)
    Scaffold(containerColor = c.bg) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).padding(Space.xxl)) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (page == 0) SortedArt() else PrivateArt()
                Spacer(Modifier.height(Space.xxl))
                Text(stringResource(title), style = AppType.xl, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(Space.md))
                Text(stringResource(body), style = AppType.base, color = c.textSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Space.xxl))
                Row(Modifier.semantics(mergeDescendants = true) { contentDescription = pageLabel }, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    repeat(PITCH_PAGES) { i ->
                        Box(Modifier.size(8.dp).background(if (i == page) c.accent else c.border, CircleShape))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (page == 0) {
                    TextButton(onClick = onSkip) { Text(stringResource(R.string.action_skip), style = AppType.base, color = c.accent) }
                } else {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.action_back), style = AppType.base, color = c.accent) }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = onNext, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
                    Text(stringResource(R.string.action_next), style = AppType.base, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** Our own drawing: three category bars sorting into place. */
@Composable
private fun SortedArt() {
    val c = AppTheme.colors
    Column(
        Modifier.size(Size.fab * 2 + Space.xxl).background(c.surfaceTint, RoundedCornerShape(Space.xl)).padding(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
    ) {
        listOf(1f to c.accent, 0.75f to c.textSecondary, 0.5f to c.border).forEach { (w, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(Space.lg).background(color, CircleShape))
                Spacer(Modifier.width(Space.sm))
                Box(Modifier.fillMaxWidth(w).height(Space.md).background(color, RoundedCornerShape(50)))
            }
        }
    }
}

/** Our own drawing: a lock on the accent tile. */
@Composable
private fun PrivateArt() {
    val c = AppTheme.colors
    Box(Modifier.size(Size.fab * 2 + Space.xxl).background(c.surfaceTint, RoundedCornerShape(Space.xl)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(Size.fab + Space.lg).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(Size.fab / 2))
        }
    }
}
