package com.example.smsclone.ui.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smsclone.R
import com.example.smsclone.data.db.AccountKind
import com.example.smsclone.data.db.BalanceKind
import com.example.smsclone.data.db.FinanceEvent
import com.example.smsclone.data.db.FinanceKind
import com.example.smsclone.domain.finance.FinanceLedger
import com.example.smsclone.ui.components.CategoryChipRow
import com.example.smsclone.ui.components.ChipItem
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.SubHeader
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType
import com.example.smsclone.ui.theme.Size
import com.example.smsclone.ui.theme.Space

private const val TAB_ALL = "all"
private const val TAB_CREDIT = "credit"
private const val TAB_DEBIT = "debit"

/**
 * One account, card or wallet: its balance and age, a card's due banner, then its money rows by month. A row opens
 * the bank's chat at the SMS it came from; the SMS is the only detail there is.
 */
@Composable
fun FinanceAccountScreen(key: String, vm: FinanceViewModel, onBack: () -> Unit, onOpenSms: (family: String, smsId: Long) -> Unit) {
    val c = AppTheme.colors
    val book by vm.book.collectAsStateWithLifecycle()
    val show by vm.showBalance.collectAsStateWithLifecycle()
    val hidden = stringResource(R.string.finance_hidden)
    var tab by rememberSaveable { mutableStateOf(TAB_ALL) }
    val account = book?.find(key)

    Column(Modifier.fillMaxSize().background(c.bg)) {
        SubHeader(account?.title ?: "", onBack = onBack)
        if (account == null) return@Column
        val now = System.currentTimeMillis()
        val rows = account.rows.filter {
            when (tab) {
                TAB_CREDIT -> FinanceLedger.isCredit(it) == true
                TAB_DEBIT -> FinanceLedger.isCredit(it) == false
                else -> true
            }
        }
        LazyColumn(Modifier.fillMaxSize().testTag("finance-rows")) {
            item { BalanceHeader(account, show, hidden, now) }
            account.currentStatement(now)?.takeIf { account.kind == AccountKind.CARD }?.let { st -> item { DueBanner(account, st, show, hidden, now) } }
            item {
                CategoryChipRow(
                    listOf(
                        ChipItem(TAB_ALL, stringResource(R.string.finance_tab_all)),
                        ChipItem(TAB_CREDIT, stringResource(R.string.finance_tab_credit)),
                        ChipItem(TAB_DEBIT, stringResource(R.string.finance_tab_debit)),
                    ),
                    selected = tab, onSelect = { tab = it },
                )
            }
            if (rows.isEmpty()) {
                item { EmptyState(stringResource(R.string.finance_no_transactions), Modifier.fillMaxWidth().padding(top = Space.xxl)) }
            }
            rows.groupBy { FinanceText.month(it.eventDate) }.forEach { (month, list) ->
                item(key = "m-$month") {
                    Text(
                        month, style = AppType.sm, color = c.textMuted, fontWeight = FontWeight.Medium,
                        modifier = Modifier.fillMaxWidth().background(c.surface).padding(horizontal = Size.gutter, vertical = Space.xs).semantics { heading() },
                    )
                }
                items(list, key = { it.smsId }) { e -> TxnRow(e, show, hidden, now) { onOpenSms(e.senderFamily, e.smsId) } }
            }
            item { Spacer(Modifier.padding(bottom = Space.xxl)) }
        }
    }
}

@Composable
private fun BalanceHeader(a: FinanceLedger.Account, show: Boolean, hidden: String, now: Long) {
    val c = AppTheme.colors
    val bal = a.balance
    val label = when {
        a.kind == FinanceLedger.OTHER -> null
        bal?.balanceKind == BalanceKind.LIMIT -> stringResource(R.string.finance_available_limit)
        bal != null && a.kind == AccountKind.WALLET -> stringResource(R.string.finance_wallet_balance)
        bal != null -> stringResource(R.string.finance_available_balance)
        a.outstanding != null -> stringResource(R.string.finance_outstanding)
        a.kind == AccountKind.CARD -> stringResource(R.string.finance_available_limit)
        else -> stringResource(R.string.finance_available_balance)
    } ?: return
    val amount = bal?.balancePaise ?: a.outstanding?.outstandingPaise
    val at = bal?.eventDate ?: a.outstanding?.eventDate ?: a.lastActivity
    val stale = FinanceText.isStale(at, now)
    Column(Modifier.fillMaxWidth().padding(horizontal = Size.gutter, vertical = Space.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = AppType.base, color = c.text)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (amount == null) stringResource(R.string.finance_no_balance) else stringResource(R.string.finance_as_of, FinanceText.date(at, now)),
                        style = AppType.xs, color = c.textMuted,
                    )
                    if (stale && amount != null) { Spacer(Modifier.width(Space.xs)); OldPill() }
                }
            }
            Text(
                FinanceText.money(amount, show, hidden), style = AppType.xl,
                color = if (stale) c.textMuted else if ((amount ?: 0) < 0) c.danger else c.text,
                modifier = Modifier.semantics { contentDescription = "$label ${FinanceText.money(amount, show, hidden)}" },
            )
        }
        // A card shows both when the bank sends both: what is left to spend and what is owed.
        if (a.kind == AccountKind.CARD && bal != null && a.outstanding != null) {
            Text(
                stringResource(R.string.finance_outstanding) + " " + FinanceText.money(a.outstanding.outstandingPaise, show, hidden),
                style = AppType.sm, color = c.textMuted,
            )
        }
        Text(stringResource(R.string.finance_powered_by_sms), style = AppType.xs, color = c.textMuted, modifier = Modifier.padding(top = Space.xs))
    }
}

/** A card's latest statement: what is due, the minimum and by when. No Pay button: this app does not pay bills. */
@Composable
private fun DueBanner(a: FinanceLedger.Account, st: FinanceEvent, show: Boolean, hidden: String, now: Long) {
    val c = AppTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Size.gutter, vertical = Space.xs)
            .background(c.surfaceTint, RoundedCornerShape(12.dp)).padding(Space.md).testTag("finance-due"),
    ) {
        Row {
            DueCell(stringResource(R.string.finance_total_due), FinanceText.money(st.totalDuePaise, show, hidden), Modifier.weight(1f))
            DueCell(stringResource(R.string.finance_min_due), FinanceText.money(st.minDuePaise, show, hidden), Modifier.weight(1f))
            DueCell(stringResource(R.string.finance_due_date), st.dueDate?.let { FinanceText.date(it, now) } ?: "—", Modifier.weight(1f))
        }
        if (a.paidSinceStatementPaise > 0) {
            Text(
                stringResource(R.string.finance_statement_paid, FinanceText.money(a.paidSinceStatementPaise, show, hidden)),
                style = AppType.xs, color = c.success, modifier = Modifier.padding(top = Space.sm),
            )
        }
    }
}

@Composable
private fun DueCell(label: String, value: String, modifier: Modifier) {
    val c = AppTheme.colors
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = AppType.xs, color = c.textMuted)
        Text(value, style = AppType.base, color = c.text, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TxnRow(e: FinanceEvent, show: Boolean, hidden: String, now: Long, onClick: () -> Unit) {
    val c = AppTheme.colors
    val label = e.merchant ?: stringResource(
        when {
            e.kind == FinanceKind.BILL_PAYMENT -> R.string.finance_row_bill_paid
            e.kind == FinanceKind.REVERSAL -> R.string.finance_row_reversal
            e.kind == FinanceKind.UNPARSED -> R.string.finance_row_unparsed
            e.direction == "credit" -> R.string.finance_row_credit
            else -> R.string.finance_row_debit
        },
    )
    val date = FinanceText.date(e.eventDate, now)
    val amount = FinanceText.money(e.amountPaise, show, hidden)
    val credit = FinanceLedger.isCredit(e)
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .semantics(mergeDescendants = true) {
                    contentDescription = "$date, $label, $amount" + when (credit) { true -> ", credit"; false -> ", debit"; null -> "" }
                    role = Role.Button
                }
                .padding(horizontal = Size.gutter, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(date, style = AppType.sm, color = c.textMuted, modifier = Modifier.widthIn(min = 56.dp))
            Spacer(Modifier.width(Space.sm))
            Text(label, style = AppType.base, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(Space.sm))
            Text(amount, style = AppType.base, color = directionColor(credit), fontWeight = FontWeight.Medium)
        }
        HorizontalDivider(color = c.border, thickness = 1.dp, modifier = Modifier.padding(start = Size.gutter))
    }
}
