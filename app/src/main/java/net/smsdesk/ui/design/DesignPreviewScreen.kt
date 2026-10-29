package net.smsdesk.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import net.smsdesk.ui.components.Avatar
import net.smsdesk.ui.components.Banner
import net.smsdesk.ui.components.CategoryChipRow
import net.smsdesk.ui.components.ChipItem
import net.smsdesk.ui.components.ColorSwatch
import net.smsdesk.ui.components.DateSeparator
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.data.db.DeliveryStatus
import net.smsdesk.ui.components.MessageBubble
import net.smsdesk.ui.components.SubHeader
import net.smsdesk.ui.components.ThreadRow
import net.smsdesk.ui.components.UnreadBadge
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space

/** Debug-only gallery of every primitive in every state. The design-system check from replica-design. */
@Composable
fun DesignPreviewScreen(onBack: () -> Unit) {
    val c = AppTheme.colors
    Scaffold(containerColor = c.bg, topBar = { SubHeader("Design preview", onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState()),
        ) {
            Section("Type") {
                Text("Display 32", style = AppType.display, color = c.text)
                Text("Title 28", style = AppType.xl, color = c.text)
                Text("Heading 20", style = AppType.lg, color = c.text)
                Text("Name 18 medium", style = AppType.md, color = c.text)
                Text("Body 16", style = AppType.base, color = c.text)
                Text("Meta 14", style = AppType.sm, color = c.textMuted)
                Text("Caption 12", style = AppType.xs, color = c.textMuted)
                Text("884421", style = AppType.otp, color = c.text)
            }
            Section("Colour roles") {
                ColorSwatch("bg", c.bg); ColorSwatch("surface", c.surface); ColorSwatch("surface-tint", c.surfaceTint)
                ColorSwatch("surface-bar", c.surfaceBar); ColorSwatch("border", c.border); ColorSwatch("text", c.text)
                ColorSwatch("text-muted", c.textMuted); ColorSwatch("accent", c.accent); ColorSwatch("accent-soft", c.accentSoft)
                ColorSwatch("danger", c.danger); ColorSwatch("success", c.success); ColorSwatch("warning", c.warning)
                Row { c.avatars.forEachIndexed { i, _ -> Avatar("A", "fam$i"); Spacer(Modifier.width(Space.sm)) } }
            }
            Section("Chips") {
                CategoryChipRow(
                    listOf(ChipItem("a", "People", true), ChipItem("b", "Updates"), ChipItem("c", "Offers", true), ChipItem("d", "Starred")),
                    selected = "a", onSelect = {},
                )
            }
            Section("Thread rows") {
                ThreadRow("Priya Sharma", "+919876543210", "Running 10 min late, order the starters", "6:19 PM", 2, false, onClick = {})
                ThreadRow("HDFCBK", "HDFCBK", "Rs.2,450.00 debited from a/c **1234 on 26-10-26 to VPA swiggy@ybl", "Yesterday", 0, true, onClick = {})
                ThreadRow("A very long sender name that should truncate nicely at the edge", "LONGNAME", "Snippet", "3 Oct", 120, false, onClick = {})
                Row(Modifier.padding(Size.gutter)) { Avatar("P", "x", selected = true); Spacer(Modifier.width(Space.sm)); UnreadBadge(7) }
            }
            Section("Bubbles") {
                DateSeparator("Today")
                MessageBubble("Hey, are we still meeting at 7 tonight?", "6:12 PM   +919876543210", outgoing = false)
                MessageBubble("Yes, see you there", "6:13 PM", outgoing = true)
                MessageBubble("Landed safe", "6:14 PM", outgoing = true, delivery = DeliveryStatus.DELIVERED)
                MessageBubble("Your code is 884421. Valid for 5 min.", "6:19 PM   VM-SBIINB", outgoing = false, otpCode = "884421", onCopyCode = {})
                MessageBubble("This one did not go through", "", outgoing = true, failed = true, onRetry = {})
                MessageBubble("On its way", "", outgoing = true, pending = true)
            }
            Section("Buttons") {
                Row {
                    Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) { Text("Primary") }
                    Spacer(Modifier.width(Space.sm))
                    OutlinedButton(onClick = {}, border = BorderStroke(1.dp, c.accent), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent)) { Text("Pay now") }
                    Spacer(Modifier.width(Space.sm))
                    TextButton(onClick = {}) { Text("Cancel", color = c.accent) }
                }
            }
            Section("Banners") {
                Banner("This app is not your SMS app, so new messages will not arrive here.", "Fix", danger = true) {}
                Spacer(Modifier.height(Space.sm))
                Banner("Notifications are turned off. You will miss new messages and codes.", "Fix") {}
            }
            Section("Empty state") {
                EmptyState("Nothing here yet. This is what an empty list looks like.", Modifier.height(320.dp))
            }
            Spacer(Modifier.height(Space.huge))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = Space.md)) {
        Text(title, style = AppType.sm, color = AppTheme.colors.textMuted, modifier = Modifier.padding(horizontal = Size.gutter, vertical = Space.sm))
        content()
    }
}
