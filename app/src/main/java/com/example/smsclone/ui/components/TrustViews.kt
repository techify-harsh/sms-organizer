package com.example.smsclone.ui.components

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smsclone.R
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.domain.MoneySenders
import com.example.smsclone.domain.SenderTrust
import com.example.smsclone.domain.SenderTrust.Level
import com.example.smsclone.domain.SenderTrust.Reason
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType
import com.example.smsclone.ui.theme.Size
import com.example.smsclone.ui.theme.Space

/** The words for a [SenderTrust.Verdict]: a short tag for rows, a sentence for the chat, each message and notifications. */
object TrustText {
    /** "HDFC Bank" for a listed header, else the header itself: the warning names what is imitated, never the sender. */
    private fun bank(v: SenderTrust.Verdict): String = MoneySenders.entry(v.imitates)?.let { MoneySenders.displayName(it.entity) } ?: v.imitates.orEmpty()

    fun tag(res: Resources, v: SenderTrust.Verdict): String? = when (v.reason) {
        null -> null
        Reason.NO_OPERATOR_CODE -> res.getString(R.string.trust_tag_grey)
        Reason.IMITATES -> res.getString(R.string.trust_tag_imitates, bank(v))
        Reason.LOOKS_LIKE -> res.getString(R.string.trust_tag_looks_like, bank(v))
        Reason.UNUSUAL_SUFFIX -> res.getString(R.string.trust_tag_suffix)
        Reason.BANK_WORDING -> res.getString(R.string.trust_tag_bank)
        Reason.OTP -> res.getString(R.string.trust_tag_otp)
        Reason.LINK -> res.getString(R.string.trust_tag_link)
    }

    fun long(res: Resources, v: SenderTrust.Verdict, address: String): String? {
        val number = SenderNormalizer.normalize(address).isPhone
        return when (v.reason) {
            null -> null
            Reason.NO_OPERATOR_CODE -> res.getString(R.string.trust_long_grey)
            Reason.IMITATES -> res.getString(R.string.trust_long_imitates, bank(v), v.imitates.orEmpty())
            Reason.LOOKS_LIKE -> res.getString(R.string.trust_long_looks_like, bank(v))
            Reason.UNUSUAL_SUFFIX -> res.getString(R.string.trust_long_suffix, bank(v))
            Reason.BANK_WORDING -> res.getString(if (number) R.string.trust_long_bank_number else R.string.trust_long_bank_unregistered)
            Reason.OTP -> res.getString(if (number) R.string.trust_long_otp_number else R.string.trust_long_otp_unregistered)
            Reason.LINK -> res.getString(R.string.trust_long_link)
        }
    }

    /**
     * The verdict a row or a chat shows: the ID alone, raised by [latestBody] when there is one; nothing for a chat whose
     * newest message ([latestAt]) is from before July 2025. A row's family is the
     * address for every sender but a number; a number counts as a contact when it shows a name.
     */
    fun forChat(family: String, name: String, latestBody: String?, latestAt: Long? = null): SenderTrust.Verdict {
        val address = family.removePrefix("id:")
        val isContact = SenderNormalizer.normalize(address).isPhone && name != SenderNormalizer.displayPhone(family)
        return SenderTrust.assess(address, latestBody, latestAt, isContact = isContact)
    }
}

@Composable
fun trustColor(level: Level): Color = when (level) {
    Level.RED -> AppTheme.colors.danger
    Level.AMBER -> AppTheme.colors.warning
    else -> AppTheme.colors.textMuted
}

/** The tag beside a sender's name on a row. Nothing for a clean sender. */
@Composable
fun TrustTag(v: SenderTrust.Verdict, modifier: Modifier = Modifier) {
    val text = TrustText.tag(LocalContext.current.resources, v) ?: return
    Text(
        text, style = AppType.sm, color = trustColor(v.level), maxLines = 1, overflow = TextOverflow.Ellipsis,
        fontWeight = if (v.red) FontWeight.Medium else FontWeight.Normal, modifier = modifier.testTag("trust-tag"),
    )
}

/** A full-width band under the chat's top bar: what is wrong with this sender, in one or two sentences. */
@Composable
fun TrustBanner(v: SenderTrust.Verdict, address: String) {
    val text = TrustText.long(LocalContext.current.resources, v, address) ?: return
    val color = trustColor(v.level)
    Row(
        Modifier.fillMaxWidth().background(color.copy(alpha = 0.12f)).padding(horizontal = Size.gutter, vertical = Space.sm).testTag("trust-banner"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (v.level == Level.GREY) Icons.Default.Info else Icons.Default.Warning, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Space.sm))
        Text(text, style = AppType.sm, color = if (v.level == Level.GREY) AppTheme.colors.textSecondary else color)
    }
}

/** One message's own warning (its OTP, link or bank wording), under its bubble. */
@Composable
fun TrustLine(v: SenderTrust.Verdict, address: String, modifier: Modifier = Modifier) {
    val text = TrustText.long(LocalContext.current.resources, v, address) ?: return
    Text(text, style = AppType.sm, color = trustColor(v.level), modifier = modifier.padding(top = 2.dp).testTag("trust-line"))
}
