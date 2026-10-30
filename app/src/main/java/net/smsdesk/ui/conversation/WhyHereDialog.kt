package net.smsdesk.ui.conversation

import androidx.compose.material3.AlertDialogDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import androidx.compose.ui.Modifier
import net.smsdesk.domain.Classifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import net.smsdesk.R
import net.smsdesk.data.db.Category
import net.smsdesk.data.db.CategorySource
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType

/** "Why is this message here?": threads_meta.categorySource and categoryReason in plain words. */
@Composable
fun WhyHereDialog(category: String, source: String, reason: String?, onMove: () -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
        title = { Text(stringResource(R.string.why_title).format(categoryName(category)), style = AppType.lg, color = c.text) },
        text = { Text(explanation(category, source, reason), style = AppType.base, color = c.text) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_got_it), color = c.accent, style = AppType.base) } },
        dismissButton = { TextButton(onClick = onMove) { Text(stringResource(R.string.action_move_to), color = c.accent, style = AppType.base) } },
    )
}

@Composable
private fun categoryName(category: String): String = stringResource(
    when (category) {
        Category.FINANCE -> R.string.tab_finance
        Category.TRANSACTIONS -> R.string.tab_transactions
        Category.PROMOTIONS -> R.string.tab_promotions
        else -> R.string.tab_personal
    },
)

@Composable
private fun explanation(category: String, source: String, reason: String?): String = when (source) {
    CategorySource.HEADER -> when (reason) {
        "P" -> stringResource(R.string.why_header_p)
        "S" -> stringResource(R.string.why_header_s)
        "T" -> stringResource(R.string.why_header_t)
        "G" -> stringResource(R.string.why_header_g)
        else -> stringResource(R.string.why_default_business)
    }
    CategorySource.KEYWORD -> when {
        reason == null -> stringResource(R.string.why_keyword_unknown).format(categoryName(category))
        category == Category.FINANCE && reason.startsWith(Classifier.SENDER_REASON) ->
            stringResource(R.string.why_money_sender).format(reason.removePrefix(Classifier.SENDER_REASON))
        category == Category.PROMOTIONS -> stringResource(R.string.why_keyword_promo).format(reason)
        else -> stringResource(R.string.why_keyword_transaction).format(reason)
    }
    CategorySource.USER -> reason?.toLongOrNull()
        ?.let { stringResource(R.string.why_user).format(TimeText.longDate(it)) }
        ?: stringResource(R.string.why_user_undated)
    else -> when (category) {
        Category.PERSONAL -> stringResource(R.string.why_default_phone)
        Category.TRANSACTIONS -> stringResource(R.string.why_default_business)
        else -> stringResource(R.string.why_default_other)
    }
}
