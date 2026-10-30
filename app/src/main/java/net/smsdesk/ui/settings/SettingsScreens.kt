package net.smsdesk.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.outlined.Quickreply
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.smsdesk.BuildConfig
import net.smsdesk.Graph
import net.smsdesk.data.settings.GroupMode
import net.smsdesk.R
import net.smsdesk.data.settings.Settings as Prefs
import net.smsdesk.notify.NotificationHealth
import net.smsdesk.notify.Notifier
import net.smsdesk.ui.AppState
import net.smsdesk.ui.components.Banner
import net.smsdesk.ui.components.SettingsRow
import net.smsdesk.ui.components.SettingsSection
import net.smsdesk.ui.components.SettingsToggleRow
import net.smsdesk.ui.components.SubHeader
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** S07: the settings shell. Rows exist only for what is built. */
@Composable
fun SettingsScreen(
    vm: PrefsViewModel,
    appState: AppState,
    onBack: () -> Unit,
    onRequestDefault: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSwipe: () -> Unit,
    onOpenQuickReplies: () -> Unit,
) {
    val c = AppTheme.colors
    val p by vm.prefs.collectAsStateWithLifecycle()
    var themeSheet by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var logoDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val context = LocalContext.current
    var logo by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(net.smsdesk.ui.AppIcon.current(context)) }
    var groupDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.title_settings), onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState())) {
            SettingsSection(stringResource(R.string.settings_section_messages))
            SettingsRow(
                title = stringResource(R.string.settings_app_status),
                subtitle = stringResource(if (appState.isDefaultSmsApp) R.string.settings_app_status_default else R.string.settings_app_status_not_default),
                icon = Icons.Default.Sms,
                danger = !appState.isDefaultSmsApp,
                chevron = !appState.isDefaultSmsApp,
                onClick = { if (!appState.isDefaultSmsApp) onRequestDefault() },
            )
            SettingsRow(stringResource(R.string.settings_general), stringResource(R.string.settings_general_sub), Icons.Default.Tune, onClick = onOpenGeneral)
            SettingsRow(stringResource(R.string.settings_notifications), stringResource(R.string.settings_notifications_sub), Icons.Default.Notifications, onClick = onOpenNotifications)
            SettingsRow(stringResource(R.string.settings_backup), null, Icons.Default.CloudUpload, onClick = onOpenBackup)
            SettingsRow(stringResource(R.string.settings_rules), stringResource(R.string.settings_rules_sub), Icons.Default.AutoDelete, onClick = onOpenRules)
            SettingsRow(stringResource(R.string.settings_swipe), null, Icons.Default.SwipeLeft, onClick = onOpenSwipe)
            SettingsToggleRow(stringResource(R.string.settings_quick_replies), stringResource(R.string.settings_quick_replies_sub), p.quickRepliesOn) { on -> vm.io { Graph.settings.setQuickRepliesOn(on) } }
            SettingsRow(stringResource(R.string.settings_quick_replies_edit), null, androidx.compose.material.icons.Icons.Outlined.Quickreply, enabled = p.quickRepliesOn, onClick = onOpenQuickReplies)
            SettingsRow(stringResource(R.string.settings_group), stringResource(R.string.settings_group_sub), Icons.Default.Groups, value = groupModeShort(p.groupMode), chevron = false) { groupDialog = true }
            SettingsRow(stringResource(R.string.settings_archive), null, Icons.Default.Archive, onClick = onOpenArchive)
            SettingsRow(stringResource(R.string.settings_blocked), null, Icons.Default.Block, onClick = onOpenBlocked)
            SettingsSection(stringResource(R.string.settings_section_look))
            SettingsToggleRow(stringResource(R.string.settings_use_system_theme), stringResource(R.string.settings_use_system_theme_sub), p.useSystemTheme) { on -> vm.io { Graph.settings.setUseSystemTheme(on) } }
            SettingsRow(
                stringResource(R.string.settings_theme), null, Icons.Default.Palette, chevron = false,
                value = if (p.useSystemTheme) "${themeLabel(p.dayTheme)} · ${themeLabel(p.nightTheme)}" else themeLabel(p.theme),
            ) { themeSheet = true }
            SettingsRow(stringResource(R.string.settings_logo), null, Icons.Default.Apps, value = logoLabel(logo), chevron = false) { logoDialog = true }
            SettingsToggleRow(stringResource(R.string.settings_classic), stringResource(R.string.settings_classic_sub), p.classicLayout) { on -> vm.io { Graph.settings.setClassicLayout(on) } }
            SettingsSection(stringResource(R.string.settings_section_app))
            SettingsRow(stringResource(R.string.settings_about), stringResource(R.string.about_version, BuildConfig.VERSION_NAME), Icons.Default.Info, onClick = onOpenAbout)
            Spacer(Modifier.height(Space.huge))
        }
    }
    if (groupDialog) {
        ChoiceDialog(
            stringResource(R.string.settings_group),
            GroupMode.ALL.map { it to groupModeLabel(it) },
            p.groupMode,
            note = stringResource(R.string.group_dialog_note),
            onPick = { vm.io { Graph.settings.setGroupMode(it) }; groupDialog = false },
            onDismiss = { groupDialog = false },
        )
    }
    if (logoDialog) LogoDialog(logo, onApply = { net.smsdesk.ui.AppIcon.set(context, it); logo = net.smsdesk.ui.AppIcon.current(context); logoDialog = false }, onDismiss = { logoDialog = false })
    if (themeSheet) ThemeSheet(
        p,
        onApply = { theme, day, night -> vm.io { if (p.useSystemTheme) { Graph.settings.setDayTheme(day); Graph.settings.setNightTheme(night) } else Graph.settings.setTheme(theme) }; themeSheet = false },
        onDismiss = { themeSheet = false },
    )
}

class NotificationSettingsViewModel : ViewModel() {
    val notify: StateFlow<Prefs.Notify> = Graph.settings.notify.stateIn(viewModelScope, SharingStarted.Eagerly, Prefs.Notify())
    fun setPersonal(on: Boolean) = viewModelScope.launch(Dispatchers.IO) { Graph.settings.setNotifyPersonal(on) }
    fun setPromotions(on: Boolean) = viewModelScope.launch(Dispatchers.IO) { Graph.settings.setNotifyPromotions(on) }
    fun setOtp(on: Boolean) = viewModelScope.launch(Dispatchers.IO) { Graph.settings.setNotifyOtp(on) }
    fun setReminders(on: Boolean) = viewModelScope.launch(Dispatchers.IO) { Graph.settings.setNotifyReminders(on) }
    fun setWakeScreen(on: Boolean) = viewModelScope.launch(Dispatchers.IO) { Graph.settings.setWakeScreen(on) }
}

/** S10: per-category toggles plus a self-check, the thing the original's users missed most. */
@Composable
fun NotificationSettingsScreen(vm: NotificationSettingsViewModel, appState: AppState, onBack: () -> Unit, onRequestDefault: () -> Unit, onOpenPhoneGuide: () -> Unit = {}) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val prefs by vm.notify.collectAsStateWithLifecycle()
    val openSystem = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    fun channelHint(channel: String): String? = when (NotificationHealth.diagnose(NotificationHealth.read(context, channel))) {
        NotificationHealth.Problem.CHANNEL_OFF -> context.getString(R.string.notif_channel_off)
        NotificationHealth.Problem.CHANNEL_SILENT -> context.getString(R.string.health_channel_silent, NotificationHealth.channelName(context, channel))
        else -> null
    }
    // Fix #1: beyond "blocked or not", name a battery or Do Not Disturb switch even before a message is missed.
    val wider = NotificationHealth.diagnose(NotificationHealth.read(context, Notifier.CHANNEL_PERSONAL))
        ?.takeIf { it == NotificationHealth.Problem.BACKGROUND_RESTRICTED || it == NotificationHealth.Problem.DND }

    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.title_notifications), onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState())) {
            when {
                !appState.isDefaultSmsApp -> Banner(stringResource(R.string.notif_check_not_default), stringResource(R.string.action_fix), danger = true, onAction = onRequestDefault)
                !appState.notificationsEnabled -> Banner(stringResource(R.string.notif_check_blocked), stringResource(R.string.action_fix), danger = true, onAction = openSystem)
                wider != null -> Banner(
                    stringResource(R.string.health_now, NotificationHealth.reason(context, wider, Notifier.CHANNEL_PERSONAL)),
                    stringResource(R.string.action_fix), danger = true,
                    onAction = { NotificationHealth.fixIntent(context, wider, Notifier.CHANNEL_PERSONAL)?.let { NotificationHealth.open(context, it) } },
                )
                else -> Banner(stringResource(R.string.notif_check_ok), stringResource(R.string.notif_check_title), onAction = openSystem)
            }
            SettingsToggleRow(stringResource(R.string.notif_people), channelHint(Notifier.CHANNEL_PERSONAL) ?: stringResource(R.string.notif_people_sub), prefs.personal, onChange = vm::setPersonal)
            SettingsToggleRow(stringResource(R.string.notif_otp), channelHint(Notifier.CHANNEL_TRANSACTIONS) ?: stringResource(R.string.notif_otp_sub), prefs.otp, onChange = vm::setOtp)
            SettingsToggleRow(stringResource(R.string.notif_offers), channelHint(Notifier.CHANNEL_PROMOTIONS) ?: stringResource(R.string.notif_offers_sub), prefs.promotions, onChange = vm::setPromotions)
            SettingsToggleRow(stringResource(R.string.notif_reminders), channelHint(Notifier.CHANNEL_REMINDERS) ?: stringResource(R.string.notif_reminders_sub), prefs.reminders, onChange = vm::setReminders)
            SettingsToggleRow(stringResource(R.string.notif_wake), stringResource(R.string.notif_wake_sub), prefs.wakeScreen, onChange = vm::setWakeScreen)
            SettingsRow(stringResource(R.string.action_open_system_settings), stringResource(R.string.notif_system_sub), onClick = openSystem)
            SettingsRow(stringResource(R.string.settings_phone_guide), stringResource(R.string.settings_phone_guide_sub), onClick = onOpenPhoneGuide)
            Spacer(Modifier.height(Space.huge))
        }
    }
}

/** Fix #1: the battery and notification extras phone makers add, the phone in hand first. */
@Composable
fun PhoneGuideScreen(onBack: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val mine = NotificationHealth.maker()
    val sections = listOf(
        NotificationHealth.Maker.SAMSUNG to (R.string.guide_samsung_title to R.string.guide_samsung),
        NotificationHealth.Maker.XIAOMI to (R.string.guide_xiaomi_title to R.string.guide_xiaomi),
        NotificationHealth.Maker.ONEPLUS_OPPO to (R.string.guide_oneplus_title to R.string.guide_oneplus),
        NotificationHealth.Maker.VIVO to (R.string.guide_vivo_title to R.string.guide_vivo),
        NotificationHealth.Maker.OTHER to (R.string.guide_other_title to R.string.guide_other),
    ).sortedBy { it.first != mine }
    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.guide_title), onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState()).testTag("phone-guide")) {
            Text(stringResource(R.string.guide_intro), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(Size.gutter))
            sections.forEach { (maker, res) ->
                Column(Modifier.fillMaxWidth().padding(horizontal = Size.gutter, vertical = Space.md)) {
                    Text(stringResource(res.first), style = AppType.base, color = c.text, fontWeight = FontWeight.Medium)
                    if (maker == mine) Text(stringResource(R.string.guide_yours), style = AppType.sm, color = c.accent)
                    Text(stringResource(res.second), style = AppType.sm, color = c.textSecondary, modifier = Modifier.padding(top = Space.xs))
                }
            }
            SettingsRow(stringResource(R.string.guide_open_notifications), onClick = {
                NotificationHealth.fixIntent(context, NotificationHealth.Problem.APP_BLOCKED, "")?.let { NotificationHealth.open(context, it) }
            })
            SettingsRow(stringResource(R.string.guide_open_app), onClick = { NotificationHealth.open(context, NotificationHealth.appDetails(context.packageName)) })
            Spacer(Modifier.height(Space.huge))
        }
    }
}

@Composable
fun groupModeLabel(v: String): String = stringResource(if (v == GroupMode.CHAT) R.string.group_chat else R.string.group_bulk)

/** The Settings row shows the one-word mode; the dialog keeps the long labels that explain it. */
@Composable
fun groupModeShort(v: String): String = stringResource(if (v == GroupMode.CHAT) R.string.group_chat_short else R.string.group_bulk_short)

private const val PRIVACY_URL = "https://smsdesk.net/privacy.html"

/** S13: version, the privacy promise in our words, the policy link and what changed. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    Scaffold(containerColor = c.bg, topBar = { SubHeader(stringResource(R.string.title_about), onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState()).padding(Size.gutter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(Space.xxl))
            // Our own mark: three sorted bars on an accent tile.
            Column(
                Modifier.size(Size.fab + Space.xl).background(c.accent, RoundedCornerShape(Space.lg)).padding(Space.lg),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.xs),
            ) {
                listOf(1f, 0.7f, 0.45f).forEach { w ->
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(w).height(Space.sm).background(c.onAccent, RoundedCornerShape(50)))
                }
            }
            Spacer(Modifier.height(Space.lg))
            Text(stringResource(R.string.app_name), style = AppType.lg, color = c.text, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = AppType.sm, color = c.textMuted)
            Spacer(Modifier.height(Space.xxl))
            Text(stringResource(R.string.about_privacy), style = AppType.base, color = c.text)
            Spacer(Modifier.height(Space.lg))
            Text(stringResource(R.string.about_sorting), style = AppType.base, color = c.textSecondary)
            Spacer(Modifier.height(Space.lg))
            // Play wants the policy reachable inside the app too. The browser fetches it; this app has no internet permission.
            SettingsRow(stringResource(R.string.about_privacy_policy), stringResource(R.string.about_privacy_policy_sub), chevron = false) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_URL))) }
            }
            Spacer(Modifier.height(Space.lg))
            Text(stringResource(R.string.about_whats_new), style = AppType.base, color = c.text, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth())
            androidx.compose.ui.res.stringArrayResource(R.array.changelog).forEach {
                Text(it, style = AppType.sm, color = c.textSecondary, modifier = Modifier.fillMaxWidth().padding(top = Space.sm))
            }
            Spacer(Modifier.height(Space.lg))
            Text(stringResource(R.string.about_open_source), style = AppType.sm, color = c.textMuted)
            Spacer(Modifier.height(Space.huge))
        }
    }
}
