package net.smsdesk.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.smsdesk.data.db.Category
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.bottomLineIfBlack
import net.smsdesk.ui.theme.topLineIfBlack
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space

// S29 Classic layout: the same components with different chrome (design/components.md, "Classic layout").

/** Accent-filled app bar: title and actions on top, the Messages / Reminders tabs inside it. */
@Composable
fun ClassicHomeHeader(
    title: String,
    tabs: List<String>,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val c = AppTheme.colors
    // Complete black keeps the bar black with white text and a white underline, like everything else in it.
    val bar = if (c.outlined) c.bg else c.accent
    val onBar = if (c.outlined) c.text else c.onAccent
    Column(Modifier.fillMaxWidth().background(bar).bottomLineIfBlack().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = Size.gutter, end = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = AppType.xl, color = onBar, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).semantics { heading() })
            actions()
        }
        Row(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, label ->
                val isSelected = i == selectedTab
                Column(
                    Modifier
                        .weight(1f)
                        .semantics { role = Role.Tab; selected = isSelected }
                        .clickable { onSelectTab(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label, style = AppType.base, color = onBar,
                        fontWeight = if (isSelected) (if (c.outlined) FontWeight.Bold else FontWeight.Medium) else FontWeight.Normal,
                        modifier = Modifier.padding(vertical = Space.md),
                    )
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (isSelected) onBar else bar))
                }
            }
        }
    }
}

/** Categories as a bottom navigation bar with icons, an unread dot on each. */
@Composable
fun ClassicCategoryBar(items: List<ChipItem>, selected: String, onSelect: (String) -> Unit) {
    val c = AppTheme.colors
    NavigationBar(containerColor = c.surfaceBar, modifier = Modifier.topLineIfBlack()) {
        items.forEach { item ->
            NavigationBarItem(
                selected = item.key == selected,
                onClick = { onSelect(item.key) },
                icon = {
                    BadgedBox(badge = { if (item.unread) Badge(containerColor = c.danger) }) {
                        Icon(categoryIcon(item.key), contentDescription = null)
                    }
                },
                label = { Text(item.label, style = AppType.sm, fontWeight = if (c.outlined && item.key == selected) FontWeight.Bold else null) },
                // Complete black: a white indicator with a black icon under the chosen category.
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = if (c.outlined) c.onAccent else c.accent, selectedTextColor = c.accent, indicatorColor = if (c.outlined) c.accent else c.surfaceTint,
                    unselectedIconColor = c.iconMuted, unselectedTextColor = c.textSecondary,
                ),
            )
        }
    }
}

private fun categoryIcon(key: String): ImageVector = when (key) {
    Category.PERSONAL -> Icons.Default.Person
    Category.FINANCE -> Icons.Default.AccountBalance
    Category.TRANSACTIONS -> Icons.AutoMirrored.Filled.ReceiptLong
    Category.PROMOTIONS -> Icons.Default.LocalOffer
    else -> Icons.Default.Star
}
