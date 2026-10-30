package net.smsdesk.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.data.sms.SmsStore
import net.smsdesk.ui.compose.ComposeScreen
import net.smsdesk.ui.conversation.ConversationScreen
import net.smsdesk.ui.conversation.ConversationViewModel
import net.smsdesk.ui.design.DesignPreviewScreen
import net.smsdesk.ui.inbox.InboxScreen
import net.smsdesk.ui.inbox.InboxViewModel
import net.smsdesk.ui.lists.ListKind
import net.smsdesk.ui.lists.ThreadListScreen
import net.smsdesk.ui.lists.ThreadListViewModel
import net.smsdesk.ui.search.SearchScreen
import net.smsdesk.ui.search.SearchViewModel
import net.smsdesk.ui.settings.AboutScreen
import net.smsdesk.ui.settings.NotificationSettingsScreen
import net.smsdesk.ui.settings.PhoneGuideScreen
import net.smsdesk.notify.NotificationHealth
import net.smsdesk.ui.settings.NotificationSettingsViewModel
import net.smsdesk.ui.settings.SettingsScreen
import net.smsdesk.ui.settings.PrefsViewModel
import net.smsdesk.ui.settings.GeneralSettingsScreen
import net.smsdesk.ui.settings.MessageRulesScreen
import net.smsdesk.ui.settings.SwipeSettingsScreen
import net.smsdesk.ui.settings.BackupScreen
import net.smsdesk.ui.settings.FirstRunFlow
import net.smsdesk.ui.reminders.NewReminderScreen
import net.smsdesk.ui.conversation.QuickRepliesScreen
import net.smsdesk.ui.conversation.QuickRepliesViewModel
import net.smsdesk.data.settings.FontSize
import androidx.compose.runtime.collectAsState
import net.smsdesk.ui.theme.AppTheme
import kotlinx.coroutines.launch

data class AppState(val isDefaultSmsApp: Boolean = false, val notificationsEnabled: Boolean = true)

sealed class NavRequest {
    data class Thread(val family: String, val focusSmsId: Long = -1, val typeNow: Boolean = false) : NavRequest()
    data class Compose(val to: String, val body: String) : NavRequest()
    data object Reminders : NavRequest()
    data object Backup : NavRequest()
}

class HomeActivity : ComponentActivity() {

    private var appState by mutableStateOf(AppState())
    private var navRequest by mutableStateOf<NavRequest?>(null)
    private var askedForRole = false

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { onStateMayHaveChanged() }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onStateMayHaveChanged() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Graph.init(this)
        handleIntent(intent)
        setContent {
            // null until DataStore has answered, so first-run logic never acts on the placeholder defaults.
            val loaded by Graph.settings.prefs.collectAsState(initial = null)
            val prefs = loaded ?: net.smsdesk.data.settings.Settings.Prefs()
            val scale = when (prefs.fontSize) { FontSize.SMALL -> 0.9f; FontSize.LARGE -> 1.15f; else -> 1f }
            AppTheme(theme = prefs.theme, useSystemTheme = prefs.useSystemTheme, fontScale = scale, dayTheme = prefs.dayTheme, nightTheme = prefs.nightTheme) { AppNav(loaded?.firstRunDone) }
            RestoreOutcome()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        onStateMayHaveChanged()
        if (!appState.isDefaultSmsApp && !askedForRole) {
            askedForRole = true
            requestDefaultRole()
        }
    }

    private fun onStateMayHaveChanged() {
        val isDefault = SmsStore.isDefaultSmsApp(this)
        appState = AppState(
            isDefaultSmsApp = isDefault,
            notificationsEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled(),
        )
        if (isDefault) {
            val wanted = buildList {
                add(Manifest.permission.READ_SMS); add(Manifest.permission.RECEIVE_SMS); add(Manifest.permission.SEND_SMS)
                add(Manifest.permission.READ_CONTACTS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                // Fix #6: only dual-SIM phones are asked; Android words this permission as "phone calls".
                if (net.smsdesk.domain.Sims.dualSlots(this@HomeActivity)) add(Manifest.permission.READ_PHONE_STATE)
            }.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
            Graph.scope.launch { Graph.ingest.fullSync() }
        }
        Graph.scope.launch { NotificationHealth.recheck(this@HomeActivity, Graph.settings) }
    }

    fun requestDefaultRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(RoleManager.ROLE_SMS) && !rm.isRoleHeld(RoleManager.ROLE_SMS)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS))
            }
        } else {
            @Suppress("DEPRECATION")
            roleLauncher.launch(
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName),
            )
        }
    }

    private fun openNotificationSettings() {
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            ACTION_OPEN_THREAD -> intent.getStringExtra(EXTRA_FAMILY)?.let { navRequest = NavRequest.Thread(it, intent.getLongExtra(EXTRA_SMS_ID, -1), intent.getBooleanExtra(EXTRA_TYPE, false)) }
            ACTION_OPEN_REMINDERS -> navRequest = NavRequest.Reminders
            ACTION_OPEN_BACKUP -> navRequest = NavRequest.Backup
            Intent.ACTION_SENDTO, Intent.ACTION_VIEW, Intent.ACTION_SEND -> {
                val data = intent.data
                val to = data?.schemeSpecificPart?.substringBefore("?")?.replace(",", " ")?.trim().orEmpty()
                val body = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                navRequest = NavRequest.Compose(to, body)
            }
        }
    }

    /** Says how a restore ended, on whatever screen is showing: it runs in the app's scope and may outlive its screen. */
    @Composable
    private fun RestoreOutcome() {
        val progress by Graph.backup.progress.collectAsState()
        var wasRunning by androidx.compose.runtime.remember { mutableStateOf(false) }
        LaunchedEffect(progress) {
            val p = progress ?: return@LaunchedEffect
            if (p.running) { wasRunning = true; return@LaunchedEffect }
            if (!wasRunning) return@LaunchedEffect
            wasRunning = false
            val text = p.result?.let { getString(R.string.restore_done, it.added, it.skipped) } ?: getString(R.string.restore_failed, p.error)
            android.widget.Toast.makeText(this@HomeActivity, text, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    @Composable
    private fun AppNav(firstRunDone: Boolean?) {
        val nav = rememberNavController()
        val request = navRequest
        var firstRunShown by androidx.compose.runtime.remember { mutableStateOf(false) }
        LaunchedEffect(firstRunDone, appState.isDefaultSmsApp) {
            if (firstRunDone == false && appState.isDefaultSmsApp && !firstRunShown) { firstRunShown = true; nav.navigate("firstrun") }
        }
        LaunchedEffect(request) {
            when (request) {
                is NavRequest.Thread -> nav.navigate("conversation/${Uri.encode(request.family)}?focus=${request.focusSmsId}&type=${request.typeNow}")
                is NavRequest.Compose -> {
                    if (request.to.isNotBlank() && request.body.isBlank()) {
                        nav.navigate("conversation/${Uri.encode(SenderNormalizer.normalize(SenderNormalizer.e164(request.to)).family)}")
                    } else {
                        nav.navigate("compose?to=${Uri.encode(request.to)}&body=${Uri.encode(request.body)}")
                    }
                }
                is NavRequest.Reminders -> nav.navigate("inbox?tab=reminders") { popUpTo("inbox?tab={tab}") { inclusive = true } }
                is NavRequest.Backup -> nav.navigate("settings/backup")
                null -> Unit
            }
            navRequest = null
        }
        NavHost(navController = nav, startDestination = "inbox?tab={tab}") {
            composable(
                "inbox?tab={tab}",
                arguments = listOf(navArgument("tab") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                val vm: InboxViewModel = viewModel()
                InboxScreen(
                    vm = vm,
                    appState = appState,
                    startOnReminders = entry.arguments?.getString("tab") == "reminders",
                    onNewReminder = { nav.navigate("reminders/new?smsId=-1&family=") },
                    onOpenThread = { nav.navigate("conversation/${Uri.encode(it)}") },
                    onCompose = { nav.navigate("compose?to=&body=") },
                    onOpenSearch = { nav.navigate("search") },
                    onOpenArchive = { nav.navigate("list/archive") },
                    onOpenBlocked = { nav.navigate("list/blocked") },
                    onOpenSettings = { nav.navigate("settings") },
                    onOpenDesign = { nav.navigate("design") },
                    onRequestDefault = { requestDefaultRole() },
                    onOpenNotificationSettings = { openNotificationSettings() },
                    onOpenPhoneGuide = { nav.navigate("settings/phone-guide") },
                    onOpenBin = { nav.navigate("bin") },
                    onOpenFinanceAccount = { nav.navigate("finance/${Uri.encode(it)}") },
                    startOnFinance = entry.arguments?.getString("tab") == "finance",
                )
            }
            composable("finance/{key}", arguments = listOf(navArgument("key") { type = NavType.StringType })) { entry ->
                val key = Uri.decode(entry.arguments?.getString("key").orEmpty())
                val fvm: net.smsdesk.ui.finance.FinanceViewModel = viewModel()
                net.smsdesk.ui.finance.FinanceAccountScreen(
                    key = key, vm = fvm, onBack = { nav.popBackStack() },
                    onOpenSms = { family, smsId -> nav.navigate("conversation/${Uri.encode(family)}?focus=$smsId") },
                )
            }
            composable("list/{kind}", arguments = listOf(navArgument("kind") { type = NavType.StringType })) { entry ->
                val kind = if (entry.arguments?.getString("kind") == "blocked") ListKind.BLOCKED else ListKind.ARCHIVE
                val vm: ThreadListViewModel = viewModel(key = "list-$kind", factory = ThreadListViewModel.Factory(kind))
                ThreadListScreen(vm = vm, onBack = { nav.popBackStack() }, onOpenThread = { nav.navigate("conversation/${Uri.encode(it)}") })
            }
            composable("search") {
                val vm: SearchViewModel = viewModel()
                SearchScreen(vm = vm, onBack = { nav.popBackStack() }, onOpenThread = { nav.navigate("conversation/${Uri.encode(it)}") })
            }
            composable("settings") {
                val pvm: PrefsViewModel = viewModel()
                SettingsScreen(
                    vm = pvm,
                    appState = appState,
                    onBack = { nav.popBackStack() },
                    onRequestDefault = { requestDefaultRole() },
                    onOpenNotifications = { nav.navigate("settings/notifications") },
                    onOpenArchive = { nav.navigate("list/archive") },
                    onOpenBlocked = { nav.navigate("list/blocked") },
                    onOpenAbout = { nav.navigate("about") },
                    onOpenGeneral = { nav.navigate("settings/general") },
                    onOpenBackup = { nav.navigate("settings/backup") },
                    onOpenRules = { nav.navigate("settings/rules") },
                    onOpenSwipe = { nav.navigate("settings/swipe") },
                    onOpenQuickReplies = { nav.navigate("settings/quick-replies") },
                )
            }
            composable("settings/general") { val pvm: PrefsViewModel = viewModel(); GeneralSettingsScreen(pvm, onBack = { nav.popBackStack() }) }
            composable("settings/rules") { val pvm: PrefsViewModel = viewModel(); MessageRulesScreen(pvm, onBack = { nav.popBackStack() }) }
            composable("settings/swipe") { val pvm: PrefsViewModel = viewModel(); SwipeSettingsScreen(pvm, onBack = { nav.popBackStack() }) }
            composable("settings/backup") { val pvm: PrefsViewModel = viewModel(); BackupScreen(pvm, onBack = { nav.popBackStack() }, onRestored = { nav.popBackStack("inbox?tab={tab}", inclusive = false) }) }
            composable("settings/quick-replies") { val qvm: QuickRepliesViewModel = viewModel(); QuickRepliesScreen(qvm, onBack = { nav.popBackStack() }) }
            composable(
                "reminders/new?smsId={smsId}&family={family}",
                arguments = listOf(navArgument("smsId") { type = NavType.LongType; defaultValue = -1L }, navArgument("family") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                val smsId = entry.arguments?.getLong("smsId")?.takeIf { it >= 0 }
                val fam = Uri.decode(entry.arguments?.getString("family").orEmpty()).ifBlank { null }
                NewReminderScreen(initialSmsId = smsId, initialFamily = fam, onBack = { nav.popBackStack() })
            }
            composable("firstrun") { FirstRunFlow(onDone = { nav.popBackStack() }) }
            composable("settings/notifications") {
                val vm: NotificationSettingsViewModel = viewModel()
                NotificationSettingsScreen(vm = vm, appState = appState, onBack = { nav.popBackStack() }, onRequestDefault = { requestDefaultRole() }, onOpenPhoneGuide = { nav.navigate("settings/phone-guide") })
            }
            composable("bin") { val bvm: net.smsdesk.ui.lists.BinViewModel = viewModel(); net.smsdesk.ui.lists.BinScreen(bvm, onBack = { nav.popBackStack() }) }
            composable("settings/phone-guide") { PhoneGuideScreen(onBack = { nav.popBackStack() }) }
            composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
            composable(
                "conversation/{family}?focus={focus}&type={type}",
                arguments = listOf(
                    navArgument("family") { type = NavType.StringType },
                    navArgument("focus") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("type") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                val family = Uri.decode(entry.arguments?.getString("family").orEmpty())
                val vm: ConversationViewModel = viewModel(key = "conv-$family", factory = ConversationViewModel.Factory(family))
                ConversationScreen(
                    vm = vm, onBack = { nav.popBackStack() },
                    focusSmsId = entry.arguments?.getLong("focus") ?: -1L,
                    typeNow = entry.arguments?.getBoolean("type") ?: false,
                    onOpenQuickReplies = { nav.navigate("settings/quick-replies") },
                    onNewReminder = { smsId, fam -> nav.navigate("reminders/new?smsId=$smsId&family=${Uri.encode(fam)}") },
                )
            }
            composable(
                "compose?to={to}&body={body}",
                arguments = listOf(
                    navArgument("to") { type = NavType.StringType; defaultValue = "" },
                    navArgument("body") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { entry ->
                ComposeScreen(
                    initialTo = Uri.decode(entry.arguments?.getString("to").orEmpty()),
                    initialBody = Uri.decode(entry.arguments?.getString("body").orEmpty()),
                    onBack = { nav.popBackStack() },
                    onSent = { family ->
                        nav.navigate("conversation/${Uri.encode(family)}") { popUpTo("inbox") }
                    },
                )
            }
            composable("design") { DesignPreviewScreen(onBack = { nav.popBackStack() }) }
        }
    }

    companion object {
        const val ACTION_OPEN_THREAD = "net.smsdesk.OPEN_THREAD"
        const val ACTION_OPEN_REMINDERS = "net.smsdesk.OPEN_REMINDERS"
        const val ACTION_OPEN_BACKUP = "net.smsdesk.OPEN_BACKUP"
        const val EXTRA_FAMILY = "family"
        const val EXTRA_SMS_ID = "sms_id"
        /** With [ACTION_OPEN_THREAD]: open with the keyboard up (the notification's Text button). */
        const val EXTRA_TYPE = "type_now"
    }
}
