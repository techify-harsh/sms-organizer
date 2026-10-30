package net.smsdesk.ui.settings

import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.db.Category
import net.smsdesk.data.settings.AutoBackup
import net.smsdesk.data.settings.DefaultFolder
import net.smsdesk.data.settings.FontSize
import net.smsdesk.data.settings.RETENTION_CHOICES
import net.smsdesk.data.settings.Settings
import net.smsdesk.data.settings.SwipeAction
import net.smsdesk.data.settings.ThemeName
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.components.RadioRow
import net.smsdesk.ui.components.SettingsRow
import net.smsdesk.ui.components.SettingsSection
import net.smsdesk.ui.components.SettingsToggleRow
import net.smsdesk.ui.components.SubHeader
import net.smsdesk.ui.components.categoryLabel
import net.smsdesk.domain.OldSmsRule
import net.smsdesk.domain.backup.Backup
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.LightColors
import net.smsdesk.ui.theme.colorsOf
import net.smsdesk.ui.theme.outlineIfBlack
import net.smsdesk.ui.theme.AccentTokens
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space
import net.smsdesk.work.OldSms
import net.smsdesk.work.Retention
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One view model for every preference screen: the prefs flow plus setters. */
class PrefsViewModel : ViewModel() {
    val prefs: StateFlow<Settings.Prefs> = Graph.settings.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, Settings.Prefs())
    fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }
}

// ---------- shared dialogs ----------

@Composable
fun ChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, note: String? = null, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
        title = { Text(title, style = AppType.lg, color = c.text) },
        text = {
            Column {
                Column(Modifier.selectableGroup()) { options.forEach { (key, label) -> RadioRow(label, selected == key) { onPick(key) } } }
                if (note != null) Text(note, style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(top = Space.md))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent) } },
    )
}

@Composable
fun TextDialog(title: String, initial: String, hint: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
        title = { Text(title, style = AppType.lg, color = c.text) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, placeholder = { Text(hint, color = c.textMuted) }, maxLines = 3,
                textStyle = AppType.base.copy(color = c.text),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.borderInput, cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(stringResource(R.string.action_save), color = c.accent) } },
        dismissButton = {
            Row {
                TextButton(onClick = { onSave("") }) { Text(stringResource(R.string.action_clear), color = c.danger) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent) }
            }
        },
    )
}

@Composable
fun retentionLabel(days: Int): String = if (days == 0) stringResource(R.string.rules_never) else stringResource(R.string.rules_days, days)

@Composable
fun swipeLabel(v: String): String = when (v) {
    SwipeAction.MARK_READ -> stringResource(R.string.swipe_mark_read); SwipeAction.MARK_UNREAD -> stringResource(R.string.swipe_mark_unread)
    SwipeAction.MOVE_TO -> stringResource(R.string.swipe_move); SwipeAction.ARCHIVE -> stringResource(R.string.swipe_archive)
    SwipeAction.DELETE -> stringResource(R.string.swipe_delete); else -> stringResource(R.string.swipe_none)
}

@Composable
fun themeLabel(v: String): String = when (v) {
    ThemeName.PLUM -> stringResource(R.string.theme_plum); ThemeName.ROSE -> stringResource(R.string.theme_rose); ThemeName.APRICOT -> stringResource(R.string.theme_apricot)
    ThemeName.MIDNIGHT -> stringResource(R.string.theme_midnight); ThemeName.GRAPHITE -> stringResource(R.string.theme_graphite)
    ThemeName.INDIGO -> stringResource(R.string.theme_indigo); ThemeName.PURPLE -> stringResource(R.string.theme_purple); ThemeName.BLACK -> stringResource(R.string.theme_black)
    else -> stringResource(R.string.theme_classic)
}

@Composable
fun fontLabel(v: String): String = when (v) { FontSize.SMALL -> stringResource(R.string.font_small); FontSize.LARGE -> stringResource(R.string.font_large); else -> stringResource(R.string.font_normal) }

@Composable
fun folderLabel(v: String): String = if (v == DefaultFolder.LAST) stringResource(R.string.general_folder_last) else categoryLabel(v)

@Composable
fun autoBackupLabel(v: String): String = when (v) { AutoBackup.DAILY -> stringResource(R.string.backup_auto_daily); AutoBackup.WEEKLY -> stringResource(R.string.backup_auto_weekly); else -> stringResource(R.string.backup_auto_off) }

// ---------- S26 General ----------

@Composable
fun GeneralSettingsScreen(vm: PrefsViewModel, onBack: () -> Unit) {
    val c = AppTheme.colors
    val p by vm.prefs.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<String?>(null) }
    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.settings_general), onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState())) {
            SettingsRow(stringResource(R.string.general_signature), stringResource(R.string.general_signature_sub), value = p.signature.ifBlank { stringResource(R.string.general_signature_none) }, chevron = false) { dialog = "signature" }
            SettingsRow(stringResource(R.string.general_default_folder), null, value = folderLabel(p.defaultFolder), chevron = false) { dialog = "folder" }
            SettingsRow(stringResource(R.string.general_font), null, value = fontLabel(p.fontSize), chevron = false) { dialog = "font" }
            SettingsToggleRow(stringResource(R.string.general_24h), null, p.use24h) { on -> vm.io { Graph.settings.setUse24h(on) } }
            Spacer(Modifier.height(Space.huge))
        }
    }
    when (dialog) {
        "signature" -> TextDialog(stringResource(R.string.general_signature), p.signature, stringResource(R.string.general_signature_sub), onSave = { vm.io { Graph.settings.setSignature(it) }; dialog = null }, onDismiss = { dialog = null })
        "folder" -> ChoiceDialog(stringResource(R.string.general_default_folder), DefaultFolder.ALL.map { it to folderLabel(it) }, p.defaultFolder, onPick = { vm.io { Graph.settings.setDefaultFolder(it) }; dialog = null }, onDismiss = { dialog = null })
        "font" -> ChoiceDialog(stringResource(R.string.general_font), FontSize.ALL.map { it to fontLabel(it) }, p.fontSize, onPick = { vm.io { Graph.settings.setFontSize(it) }; dialog = null }, onDismiss = { dialog = null })
    }
}

// ---------- S09 Message rules ----------

@Composable
fun MessageRulesScreen(vm: PrefsViewModel, onBack: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val p by vm.prefs.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<String?>(null) }
    /** A Clear old messages choice (tabs, months) waiting for the user's yes before the rule runs with it. */
    var clearOldAsk by remember { mutableStateOf<Pair<Set<String>, Int>?>(null) }
    val scope = rememberCoroutineScope()
    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.settings_rules), onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState())) {
            SettingsRow(stringResource(R.string.rules_otp), null, value = retentionLabel(p.deleteOtpAfterDays), chevron = false) { dialog = "otp" }
            SettingsRow(stringResource(R.string.rules_promo), null, value = retentionLabel(p.deletePromoAfterDays), chevron = false) { dialog = "promo" }
            SettingsRow(stringResource(R.string.rules_blocked), null, value = retentionLabel(p.deleteBlockedAfterDays), chevron = false) { dialog = "blocked" }
            Text(stringResource(R.string.rules_hint), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(Size.gutter))
            Row(Modifier.padding(horizontal = Size.gutter)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { Retention.run() }
                        withContext(Dispatchers.Main) { Toast.makeText(context, context.getString(R.string.rules_cleaned, n), Toast.LENGTH_SHORT).show() }
                    }
                }, border = androidx.compose.foundation.BorderStroke(1.dp, c.accent), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent)) {
                    Text(stringResource(R.string.action_clean_now), style = AppType.base)
                }
            }
            ClearOldSection(p, onChange = { on, tabs, months ->
                when {
                    // A tab added or a shorter age while on clears more: say so first, like turning it on.
                    on && (!p.clearOldOn || OldSmsRule.widens(p.clearOldTabs, p.clearOldMonths, tabs, months)) ->
                        if (tabs.isEmpty()) Toast.makeText(context, context.getString(R.string.clear_old_none), Toast.LENGTH_SHORT).show()
                        else clearOldAsk = tabs to months
                    else -> vm.io { Graph.settings.setClearOld(on && tabs.isNotEmpty(), tabs, months) }
                }
            }, onPickAge = { dialog = "clear_age" })
            Spacer(Modifier.height(Space.huge))
        }
    }
    clearOldAsk?.let { (tabs, months) ->
        val tabNames = OldSmsRule.TABS.filter { it in tabs }.map { categoryLabel(it) }.joinToString(", ")
        AlertDialog(
            onDismissRequest = { clearOldAsk = null }, containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
            title = { Text(stringResource(R.string.clear_old_confirm_title), style = AppType.lg, color = c.text) },
            text = { Text(stringResource(R.string.clear_old_confirm, clearOldAgeLabel(months), tabNames), style = AppType.base, color = c.text) },
            confirmButton = {
                TextButton(onClick = {
                    clearOldAsk = null
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { Graph.settings.setClearOld(true, tabs, months); OldSms.run() }
                        withContext(Dispatchers.Main) { Toast.makeText(context, context.getString(R.string.clear_old_done, n), Toast.LENGTH_SHORT).show() }
                    }
                }) { Text(stringResource(R.string.action_turn_on), color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { clearOldAsk = null }) { Text(stringResource(R.string.action_cancel), color = c.accent) } },
        )
    }
    val options = RETENTION_CHOICES.map { it.toString() to retentionLabel(it) }
    when (dialog) {
        "otp" -> ChoiceDialog(stringResource(R.string.rules_otp), options, p.deleteOtpAfterDays.toString(), onPick = { vm.io { Graph.settings.setDeleteOtpAfterDays(it.toInt()) }; dialog = null }, onDismiss = { dialog = null })
        "promo" -> ChoiceDialog(stringResource(R.string.rules_promo), options, p.deletePromoAfterDays.toString(), onPick = { vm.io { Graph.settings.setDeletePromoAfterDays(it.toInt()) }; dialog = null }, onDismiss = { dialog = null })
        "blocked" -> ChoiceDialog(stringResource(R.string.rules_blocked), options, p.deleteBlockedAfterDays.toString(), onPick = { vm.io { Graph.settings.setDeleteBlockedAfterDays(it.toInt()) }; dialog = null }, onDismiss = { dialog = null })
        "clear_age" -> ChoiceDialog(stringResource(R.string.clear_old_age), OldSmsRule.MONTHS.map { it.toString() to clearOldAgeLabel(it) }, p.clearOldMonths.toString(), onPick = { picked ->
            dialog = null
            val months = picked.toInt()
            if (p.clearOldOn && OldSmsRule.widens(p.clearOldTabs, p.clearOldMonths, p.clearOldTabs, months)) clearOldAsk = p.clearOldTabs to months
            else vm.io { Graph.settings.setClearOld(p.clearOldOn, p.clearOldTabs, months) }
        }, onDismiss = { dialog = null })
    }
}

@Composable
fun clearOldAgeLabel(months: Int): String = when (months) {
    3 -> stringResource(R.string.clear_old_3); 6 -> stringResource(R.string.clear_old_6); else -> stringResource(R.string.clear_old_12)
}

/** Message rules › Clear old messages: the switch, the age, and one box per tab. Every change goes through [onChange]. */
@Composable
private fun ClearOldSection(p: Settings.Prefs, onChange: (on: Boolean, tabs: Set<String>, months: Int) -> Unit, onPickAge: () -> Unit) {
    val c = AppTheme.colors
    SettingsSection(stringResource(R.string.clear_old_title))
    val tabNames = OldSmsRule.TABS.filter { it in p.clearOldTabs }.map { categoryLabel(it) }.joinToString(", ")
    val sub = if (p.clearOldOn) stringResource(R.string.clear_old_on_sub, clearOldAgeLabel(p.clearOldMonths), tabNames) else stringResource(R.string.clear_old_off)
    SettingsToggleRow(stringResource(R.string.clear_old_title), sub, p.clearOldOn) { on -> onChange(on, p.clearOldTabs, p.clearOldMonths) }
    SettingsRow(stringResource(R.string.clear_old_age), null, value = clearOldAgeLabel(p.clearOldMonths), chevron = false, onClick = onPickAge)
    Text(stringResource(R.string.clear_old_tabs), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(start = Size.gutter, end = Size.gutter, top = Space.md))
    OldSmsRule.TABS.forEach { tab ->
        val ticked = tab in p.clearOldTabs
        Row(
            Modifier.fillMaxWidth().height(Size.settingsRow)
                .toggleable(value = ticked, role = Role.Checkbox) { onChange(p.clearOldOn, if (it) p.clearOldTabs + tab else p.clearOldTabs - tab, p.clearOldMonths) }
                .padding(horizontal = Size.gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(categoryLabel(tab), style = AppType.base, color = c.text, modifier = Modifier.weight(1f))
            Checkbox(checked = ticked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.borderInput, checkmarkColor = c.onAccent))
        }
    }
    Text(stringResource(R.string.clear_old_hint), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(Size.gutter))
}

// ---------- S11 Swipe actions ----------

@Composable
fun SwipeSettingsScreen(vm: PrefsViewModel, onBack: () -> Unit) {
    val c = AppTheme.colors
    val p by vm.prefs.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<String?>(null) }
    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.settings_swipe), onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState())) {
            SettingsToggleRow(stringResource(R.string.swipe_change_tabs), stringResource(R.string.swipe_change_tabs_sub), p.changeTabsOnSwipe) { on -> vm.io { Graph.settings.setChangeTabsOnSwipe(on) } }
            SettingsRow(stringResource(R.string.swipe_left), null, value = swipeLabel(p.swipeLeft), chevron = false) { dialog = "left" }
            SettingsRow(stringResource(R.string.swipe_right), null, value = swipeLabel(p.swipeRight), chevron = false) { dialog = "right" }
            SettingsToggleRow(stringResource(R.string.swipe_confirm_delete), stringResource(R.string.swipe_confirm_delete_sub), p.confirmSwipeDelete) { on -> vm.io { Graph.settings.setConfirmSwipeDelete(on) } }
            Spacer(Modifier.height(Space.huge))
        }
    }
    val options = SwipeAction.ALL.map { it to swipeLabel(it) }
    when (dialog) {
        "left" -> ChoiceDialog(stringResource(R.string.swipe_left), options, p.swipeLeft, onPick = { vm.io { Graph.settings.setSwipeLeft(it) }; dialog = null }, onDismiss = { dialog = null })
        "right" -> ChoiceDialog(stringResource(R.string.swipe_right), options, p.swipeRight, onPick = { vm.io { Graph.settings.setSwipeRight(it) }; dialog = null }, onDismiss = { dialog = null })
    }
}

// ---------- S12 Theme sheet ----------

/**
 * Light themes, then dark ones. Following the system, one of each is picked (by day, at night); otherwise one theme
 * across both lists. Each row shows the theme's ground with its accent on it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSheet(p: Settings.Prefs, onApply: (theme: String, day: String, night: String) -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    val follow = p.useSystemTheme
    var chosen by remember { mutableStateOf(p.theme.takeIf { it in ThemeName.ALL } ?: ThemeName.CLASSIC) }
    var day by remember { mutableStateOf(p.dayTheme.takeIf { it in ThemeName.LIGHT } ?: ThemeName.CLASSIC) }
    var night by remember { mutableStateOf(p.nightTheme.takeIf { it in ThemeName.DARK } ?: ThemeName.MIDNIGHT) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg, modifier = Modifier.outlineIfBlack(BottomSheetDefaults.ExpandedShape)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.theme_title), style = AppType.lg, color = c.text, modifier = Modifier.padding(bottom = Space.xs).semantics { heading() })
            if (follow) Text(stringResource(R.string.theme_follow_note), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(bottom = Space.sm))
            listOf(ThemeName.LIGHT to (if (follow) R.string.theme_light_day else R.string.theme_light), ThemeName.DARK to (if (follow) R.string.theme_dark_night else R.string.theme_dark)).forEach { (names, title) ->
                Text(stringResource(title), style = AppType.sm, color = c.accentLink, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = Space.md, bottom = Space.xs).semantics { heading() })
                Column(Modifier.selectableGroup()) {
                    names.forEach { name ->
                        val selected = if (!follow) chosen == name else if (ThemeName.isDark(name)) night == name else day == name
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThemeSwatch(name, Modifier.padding(start = Space.lg))
                            RadioRow(label = themeLabel(name), selected = selected, onSelect = { if (!follow) chosen = name else if (ThemeName.isDark(name)) night = name else day = name })
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), style = AppType.base, color = c.accentLink) }
                Spacer(Modifier.width(Space.sm))
                Button(onClick = { onApply(chosen, day, night) }, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) { Text(stringResource(R.string.action_apply), style = AppType.base) }
            }
        }
    }
}

// ---------- Logo ----------

@Composable
fun logoLabel(v: String): String = if (v == net.smsdesk.ui.AppIcon.MONO) stringResource(R.string.logo_mono) else stringResource(R.string.logo_teal)

/** Settings › Logo: the two launcher icons side by side, and what a switch can do to the home screen, before it happens. */
@Composable
fun LogoDialog(current: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    var chosen by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
        title = { Text(stringResource(R.string.settings_logo), style = AppType.lg, color = c.text) },
        text = {
            Column {
                Column(Modifier.selectableGroup()) {
                    net.smsdesk.ui.AppIcon.ALL.forEach { key ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LogoPreview(key, Modifier.padding(start = Space.sm))
                            RadioRow(logoLabel(key), chosen == key) { chosen = key }
                        }
                    }
                }
                Text(stringResource(R.string.logo_warning), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(top = Space.md))
            }
        },
        confirmButton = {
            TextButton(onClick = { if (chosen == current) onDismiss() else onApply(chosen) }) { Text(stringResource(R.string.action_apply), color = c.accent, fontWeight = FontWeight.Medium) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent) } },
    )
}

/** The launcher icon drawn from its own layers: the ground, then the lines (adaptive icons cannot be painted directly). */
@Composable
private fun LogoPreview(key: String, modifier: Modifier = Modifier) {
    val mono = key == net.smsdesk.ui.AppIcon.MONO
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Box(
        modifier.size(Size.touch).clip(shape).background(if (mono) androidx.compose.ui.graphics.Color.Black else LightColors.accent).outlineIfBlack(shape),
        contentAlignment = Alignment.Center,
    ) {
        // The 108dp layer's lines sit in its middle 66dp; drawn at 72dp they fill the 48dp tile as on a launcher.
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(if (mono) R.drawable.ic_launcher_mono_foreground else R.drawable.ic_launcher_foreground),
            contentDescription = null, modifier = Modifier.requiredSize(72.dp),
        )
    }
}

/** The theme's ground with its accent as a dot; Black shows its white outline. */
@Composable
private fun ThemeSwatch(name: String, modifier: Modifier = Modifier) {
    val t = colorsOf(name)
    Box(modifier.size(Size.icon).background(t.bg, CircleShape).border(1.dp, if (t.outlined) t.border else AppTheme.colors.border, CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(10.dp).background(t.accent, CircleShape))
    }
}

// ---------- S08 Backup & restore ----------

@Composable
fun BackupScreen(vm: PrefsViewModel, onBack: () -> Unit, onRestored: () -> Unit = onBack) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val p by vm.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val restoreConfirm = stringResource(R.string.confirm_restore)
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) { runCatching { Graph.backup.exportTo(uri) } }
            busy = false
            withContext(Dispatchers.Main) {
                r.onSuccess { Toast.makeText(context, context.getString(R.string.backup_done, it.messages, sizeLabel(it.bytes)), Toast.LENGTH_LONG).show() }
                    .onFailure { Toast.makeText(context, context.getString(R.string.backup_failed, it.message), Toast.LENGTH_LONG).show() }
            }
        }
    }
    // The restore runs in the app's scope (leaving this screen used to cancel it halfway); HomeActivity says when it is done.
    val progress by Graph.backup.progress.collectAsStateWithLifecycle()
    val restoring = progress?.takeIf { it.running }
    // A restore this screen watched run: when it is done, close and land on the restored inbox (the toast says how many).
    var watched by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(progress?.phase) {
        if (progress?.running == true) watched = true
        else if (watched && progress?.phase == Backup.RestoreProgress.Phase.DONE) { watched = false; onRestored() }
        else if (progress?.phase == Backup.RestoreProgress.Phase.FAILED) watched = false
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) Graph.backup.startRestore(uri) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            vm.io { Graph.settings.setBackupFolderUri(uri.toString()); if (p.autoBackup == AutoBackup.OFF) Graph.settings.setAutoBackup(AutoBackup.WEEKLY) }
        }
    }
    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.settings_backup), onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(Size.gutter)) {
                Text("${stringResource(R.string.backup_last)}: ${if (p.lastBackupAt == 0L) stringResource(R.string.backup_never) else TimeText.dateTime(p.lastBackupAt)}", style = AppType.md, color = c.text)
                Text("${stringResource(R.string.backup_size)}: ${if (p.lastBackupBytes == 0L) stringResource(R.string.backup_never) else sizeLabel(p.lastBackupBytes)}", style = AppType.base, color = c.textSecondary)
                // Fix #3: say when the last attempt failed, or when the schedule has quietly stopped.
                backupWarning(p, System.currentTimeMillis())?.let { warning ->
                    Spacer(Modifier.height(Space.sm))
                    Text(
                        if (warning == BackupWarning.FAILED) stringResource(R.string.backup_last_failed, TimeText.dateTime(p.lastBackupErrorAt), p.lastBackupError)
                        else stringResource(R.string.backup_overdue),
                        style = AppType.sm, color = c.danger, modifier = Modifier.testTag("backup-warning"),
                    )
                }
                Spacer(Modifier.height(Space.sm))
                Text(stringResource(R.string.backup_explainer), style = AppType.sm, color = c.textMuted)
                Spacer(Modifier.height(Space.lg))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Button(onClick = { create.launch("inbox-backup-${TimeText.fileStamp()}.json") }, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) { Text(stringResource(R.string.action_backup_file), style = AppType.base) }
                    OutlinedButton(onClick = { dialog = "restore" }, enabled = !busy && restoring == null, border = androidx.compose.foundation.BorderStroke(1.dp, c.accent), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent)) { Text(stringResource(R.string.action_restore_file), style = AppType.base) }
                }
                if (busy) Text(stringResource(R.string.backup_working), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(top = Space.sm))
                restoring?.let { RestoreProgressView(it, Modifier.padding(top = Space.md)) }
            }
            SettingsRow(stringResource(R.string.backup_folder), p.backupFolderUri.ifBlank { null }?.let { Uri.parse(it).lastPathSegment } ?: stringResource(R.string.backup_folder_none), chevron = true) { tree.launch(null) }
            SettingsRow(stringResource(R.string.backup_auto), null, value = autoBackupLabel(p.autoBackup), enabled = p.backupFolderUri.isNotBlank(), chevron = false) { dialog = "auto" }
            SettingsRow(stringResource(R.string.backup_now), null, enabled = p.backupFolderUri.isNotBlank() && !busy, chevron = false) {
                scope.launch {
                    busy = true
                    val r = withContext(Dispatchers.IO) { runCatching { Graph.backup.backupToFolder(Uri.parse(p.backupFolderUri)) } }
                    busy = false
                    r.onSuccess { Toast.makeText(context, context.getString(R.string.backup_done, it.messages, sizeLabel(it.bytes)), Toast.LENGTH_LONG).show() }
                        .onFailure { e -> withContext(Dispatchers.IO) { Graph.settings.setBackupError(System.currentTimeMillis(), Graph.notifier.backupFailureReason(e)) } }
                }
            }
            Spacer(Modifier.height(Space.huge))
        }
    }
    when (dialog) {
        "auto" -> ChoiceDialog(stringResource(R.string.backup_auto), AutoBackup.ALL.map { it to autoBackupLabel(it) }, p.autoBackup, onPick = { vm.io { Graph.settings.setAutoBackup(it) }; dialog = null }, onDismiss = { dialog = null })
        "restore" -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
            text = { Text(restoreConfirm, color = c.text, style = AppType.base) },
            confirmButton = { TextButton(onClick = { dialog = null; open.launch(arrayOf("application/json", "*/*")) }) { Text(stringResource(R.string.action_restore_file), color = c.accent) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel), color = c.accent) } },
        )
    }
}

enum class BackupWarning { FAILED, OVERDUE }

/** FAILED when the newest attempt failed; OVERDUE when auto-backup is on and the last good one is two days past its schedule. */
fun backupWarning(p: net.smsdesk.data.settings.Settings.Prefs, now: Long): BackupWarning? {
    if (p.lastBackupErrorAt > p.lastBackupAt) return BackupWarning.FAILED
    val days = when (p.autoBackup) { AutoBackup.DAILY -> 1; AutoBackup.WEEKLY -> 7; else -> return null }
    if (p.backupFolderUri.isBlank() || p.lastBackupAt == 0L) return null
    return if (now - p.lastBackupAt > (days + 2) * 86_400_000L) BackupWarning.OVERDUE else null
}

fun sizeLabel(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

// ---------- S02b first-run backup check ----------

@Composable
fun FirstRunRestoreScreen(onDone: () -> Unit) {
    val c = AppTheme.colors
    // The app's scope: this screen leaves composition at once, which would cancel a write launched from its own scope.
    val finish: () -> Unit = { Graph.scope.launch { Graph.settings.setFirstRunDone(true) }; onDone() }
    // Fix #3: the restore runs in the app scope, so Skip stays live and leaving this screen never cancels it.
    val progress by Graph.backup.progress.collectAsStateWithLifecycle()
    var started by rememberSaveable { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null && Graph.backup.startRestore(uri)) started = true }
    // Only this screen, while it is showing, moves on when the restore ends. After Skip it is gone, so a late finish
    // can no longer pop the inbox off the back stack (0.4.0: a blank screen until the app was closed).
    LaunchedEffect(started, progress?.phase) {
        if (!started) return@LaunchedEffect
        when (progress?.phase) {
            Backup.RestoreProgress.Phase.DONE -> finish()
            Backup.RestoreProgress.Phase.FAILED -> started = false
            else -> Unit
        }
    }
    val running = progress?.takeIf { it.running }
    Scaffold(containerColor = c.bg) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).padding(Space.xxl), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(Size.fab + Space.xxl).background(c.surfaceTint, CircleShape))
            Spacer(Modifier.height(Space.xxl))
            Text(stringResource(R.string.firstrun_title), style = AppType.xl, color = c.text, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(Space.md))
            Text(stringResource(R.string.firstrun_body), style = AppType.base, color = c.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(Space.xxxl))
            Button(onClick = { open.launch(arrayOf("application/json", "*/*")) }, enabled = running == null, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) { Text(stringResource(R.string.action_restore_file), style = AppType.base) }
            if (running != null) {
                RestoreProgressView(running, Modifier.padding(top = Space.md))
                Text(stringResource(R.string.restore_in_background), style = AppType.sm, color = c.textMuted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = Space.sm))
            }
            TextButton(onClick = finish) { Text(stringResource(R.string.action_skip), style = AppType.base, color = c.accent, fontWeight = FontWeight.Medium) }
        }
    }
}

/** What a running restore is doing, with a bar: filling while messages are added, moving while the file is read or finished. */
@Composable
fun RestoreProgressView(p: Backup.RestoreProgress, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val label = when (p.phase) {
        Backup.RestoreProgress.Phase.ADDING -> stringResource(R.string.restore_adding, "%,d".format(p.done), "%,d".format(p.total))
        Backup.RestoreProgress.Phase.SORTING -> stringResource(R.string.restore_sorting)
        Backup.RestoreProgress.Phase.FINISHING -> stringResource(R.string.restore_finishing)
        else -> stringResource(R.string.restore_reading)
    }
    Column(modifier.fillMaxWidth().testTag("restore-progress").semantics(mergeDescendants = true) {}) {
        Text(label, style = AppType.sm, color = c.text)
        Spacer(Modifier.height(Space.xs))
        if (p.phase == Backup.RestoreProgress.Phase.ADDING && p.total > 0) {
            LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, Modifier.fillMaxWidth(), color = c.accent, trackColor = c.accentSoft)
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.accent, trackColor = c.accentSoft)
        }
    }
}
