package net.smsdesk.ui.finance

import net.smsdesk.ui.theme.blackOutline
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.db.AccountKind
import net.smsdesk.data.db.BalanceKind
import net.smsdesk.domain.finance.FinanceLedger
import net.smsdesk.domain.parse.Extractors
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.ui.components.HeaderIcon
import net.smsdesk.ui.components.HomeHeader
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.topLineIfBlack
import net.smsdesk.ui.theme.outlineIfBlack
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class FinanceViewModel : ViewModel() {
    /** Null until the first read, so the page does not flash "no accounts" while it loads. */
    val book: StateFlow<FinanceLedger.Book?> = Graph.db.finance().observeAll()
        .map { events -> FinanceLedger.build(events) { id -> Graph.finance.parser.rules.issuer(id)?.name ?: id } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val showBalance: StateFlow<Boolean> = Graph.settings.prefs.map { it.financeShowBalance }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setShowBalance(on: Boolean) = viewModelScope.launch { Graph.settings.setFinanceShowBalance(on) }

    fun refresh(onDone: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) { Graph.ingest.refreshFinance() }
        onDone()
    }
}

/** Dates on Finance: "27 Oct" this year, "9 Sep 2023" otherwise, so an old balance never looks current. */
object FinanceText {
    private const val DAY = 24 * 60 * 60 * 1000L
    const val STALE_DAYS = 30

    fun date(ms: Long, now: Long = System.currentTimeMillis()): String {
        val y = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.YEAR)
        val ny = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR)
        return SimpleDateFormat(if (y == ny) "d MMM" else "d MMM yyyy", Locale.getDefault()).format(Date(ms))
    }

    fun month(ms: Long): String = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(ms))
    fun isStale(ms: Long, now: Long = System.currentTimeMillis()) = now - ms > STALE_DAYS * DAY
    fun money(paise: Long?, show: Boolean, hidden: String): String = when {
        paise == null -> "—"
        !show -> hidden
        else -> (if (paise < 0) "-" else "") + Extractors.rupees(kotlin.math.abs(paise))
    }
}

/** The Finance tab: Accounts, Credit cards and Wallets, each row a balance with its age. */
@Composable
fun FinanceTab(vm: FinanceViewModel, onOpenAccount: (String) -> Unit, onOpenSettings: () -> Unit, showHeader: Boolean = true) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val book by vm.book.collectAsStateWithLifecycle()
    val show by vm.showBalance.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    val hidden = stringResource(R.string.finance_hidden)

    val menu: @Composable () -> Unit = {
        Box {
            HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { menuOpen = true }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = c.bg, border = blackOutline()) {
                DropdownMenuItem(text = { Text(stringResource(R.string.finance_refresh)) }, onClick = {
                    menuOpen = false
                    vm.refresh { Toast.makeText(context, R.string.finance_refreshed, Toast.LENGTH_SHORT).show() }
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.menu_settings)) }, onClick = { menuOpen = false; onOpenSettings() })
            }
        }
    }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        if (showHeader) {
            HomeHeader(stringResource(R.string.title_finance)) { menu() }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { menu() }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = Size.gutter, end = Size.gutter, top = Space.sm, bottom = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.finance_show_balance), style = AppType.base, color = c.text)
                Text(stringResource(R.string.finance_show_balance_hint), style = AppType.xs, color = c.textMuted)
            }
            Switch(
                checked = show, onCheckedChange = { vm.setShowBalance(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = c.accent),
                modifier = Modifier.semantics { contentDescription = context.getString(R.string.finance_show_balance) },
            )
        }
        val b = book
        Box(Modifier.weight(1f)) {
            when {
                b == null -> Unit
                b.isEmpty -> EmptyState(stringResource(R.string.finance_empty), Modifier.fillMaxSize())
                else -> LazyColumn(Modifier.fillMaxSize().testTag("finance-list")) {
                    section(R.string.finance_accounts, Icons.Default.AccountBalance, b.accounts, show, hidden, onOpenAccount)
                    section(R.string.finance_cards, Icons.Default.CreditCard, b.cards, show, hidden, onOpenAccount)
                    section(R.string.finance_wallets, Icons.Default.AccountBalanceWallet, b.wallets, show, hidden, onOpenAccount)
                    section(R.string.finance_other, Icons.Default.ReceiptLong, b.other, show, hidden, onOpenAccount)
                    item { Spacer(Modifier.padding(bottom = Space.xxl)) }
                }
            }
        }
        // True for us: parsing happens on the phone, nothing leaves it.
        Row(
            Modifier.fillMaxWidth().background(c.surfaceTint).topLineIfBlack().padding(horizontal = Size.gutter, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = c.success, modifier = Modifier.size(Size.iconSm))
            Spacer(Modifier.width(Space.sm))
            Text(stringResource(R.string.finance_footer), style = AppType.xs, color = c.textMuted)
        }
    }
}

private fun LazyListScope.section(
    title: Int, icon: ImageVector, list: List<FinanceLedger.Account>, show: Boolean, hidden: String, onOpen: (String) -> Unit,
) {
    if (list.isEmpty()) return
    item(key = "h-$title") { SectionHeader(stringResource(title), icon) }
    items(list, key = { it.key }) { a -> AccountRow(a, show, hidden) { onOpen(a.key) } }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = Space.lg)) {
        Row(Modifier.padding(horizontal = Size.gutter, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(Size.iconSm))
            Spacer(Modifier.width(Space.sm))
            Text(title, style = AppType.sm, color = c.accent, fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() })
        }
        HorizontalDivider(color = c.border, thickness = 1.dp)
    }
}

@Composable
private fun AccountRow(a: FinanceLedger.Account, show: Boolean, hidden: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    val now = System.currentTimeMillis()
    val stale = a.kind != FinanceLedger.OTHER && FinanceText.isStale(a.asOf, now)
    val bal = a.balance
    val amount: Long? = when {
        a.kind == FinanceLedger.OTHER -> null
        bal != null -> bal.balancePaise
        a.kind == AccountKind.CARD -> a.outstanding?.outstandingPaise
        else -> null
    }
    val asOf = FinanceText.date(a.asOf, now)
    val line1 = when {
        a.kind == FinanceLedger.OTHER -> stringResource(R.string.finance_messages_count, a.rows.size)
        bal != null && bal.balanceKind == BalanceKind.LIMIT -> stringResource(R.string.finance_limit_as_of, asOf)
        bal != null -> stringResource(R.string.finance_avl_bal_as_of, asOf)
        a.kind == AccountKind.CARD && a.outstanding != null -> stringResource(R.string.finance_outstanding_as_of, FinanceText.date(a.outstanding.eventDate, now))
        else -> stringResource(R.string.finance_no_balance) + " · " + stringResource(R.string.finance_last_seen, asOf)
    }
    val st = a.currentStatement(now)
    val dueLine = if (a.kind == AccountKind.CARD && st?.dueDate != null) {
        if (a.statementPaid) stringResource(R.string.finance_due_paid, FinanceText.date(st.dueDate, now))
        else stringResource(R.string.finance_due_on, FinanceText.date(st.dueDate, now), FinanceText.money(st.totalDuePaise, show, hidden))
    } else null
    val dueSoon = dueLine != null && !a.statementPaid && st?.dueDate?.let { it >= now - 86_400_000L } == true
    val amountText = if (amount == null) "" else FinanceText.money(amount, show, hidden)
    val described = listOfNotNull(a.title, amountText.ifEmpty { null }, line1, dueLine, if (stale) stringResource(R.string.finance_old) else null).joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = described; role = Role.Button }
            .padding(start = Size.gutter, end = Space.sm, top = Space.md, bottom = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(a.title, style = AppType.base, color = c.text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(line1, style = AppType.xs, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (stale) { Spacer(Modifier.width(Space.xs)); OldPill() }
            }
            if (dueLine != null) Text(dueLine, style = AppType.xs, color = if (dueSoon) c.warning else c.textMuted, maxLines = 1)
        }
        if (amountText.isNotEmpty()) {
            Text(
                amountText, style = AppType.base,
                color = if (stale) c.textMuted else if ((amount ?: 0) < 0) c.danger else c.text,
                fontWeight = if (stale) FontWeight.Normal else FontWeight.Medium,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.iconMuted)
    }
}

/** The grey marker on a balance older than 30 days. */
@Composable
fun OldPill() {
    val c = AppTheme.colors
    Text(
        stringResource(R.string.finance_old), style = AppType.xs, color = c.textMuted,
        modifier = Modifier.background(c.surface, RoundedCornerShape(50)).outlineIfBlack(RoundedCornerShape(50)).padding(horizontal = Space.sm),
    )
}

/** Amount colours: green in, red out, grey when the SMS did not say. */
@Composable
fun directionColor(credit: Boolean?): Color = when (credit) {
    true -> AppTheme.colors.success
    false -> AppTheme.colors.danger
    null -> AppTheme.colors.textMuted
}
