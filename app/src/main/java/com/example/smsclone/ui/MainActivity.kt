package com.example.smsclone.ui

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
import com.example.smsclone.Graph
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.data.sms.SmsStore
import com.example.smsclone.ui.compose.ComposeScreen
import com.example.smsclone.ui.conversation.ConversationScreen
import com.example.smsclone.ui.conversation.ConversationViewModel
import com.example.smsclone.ui.design.DesignPreviewScreen
import com.example.smsclone.ui.inbox.InboxScreen
import com.example.smsclone.ui.inbox.InboxViewModel
import com.example.smsclone.ui.lists.ListKind
import com.example.smsclone.ui.lists.ThreadListScreen
import com.example.smsclone.ui.lists.ThreadListViewModel
import com.example.smsclone.ui.search.SearchScreen
import com.example.smsclone.ui.search.SearchViewModel
import com.example.smsclone.ui.settings.AboutScreen
import com.example.smsclone.ui.settings.NotificationSettingsScreen
import com.example.smsclone.ui.settings.PhoneGuideScreen
import com.example.smsclone.notify.NotificationHealth
import com.example.smsclone.ui.settings.NotificationSettingsViewModel
import com.example.smsclone.ui.settings.SettingsScreen
import com.example.smsclone.ui.settings.PrefsViewModel
import com.example.smsclone.ui.settings.GeneralSettingsScreen
import com.example.smsclone.ui.settings.MessageRulesScreen
import com.example.smsclone.ui.settings.SwipeSettingsScreen
import com.example.smsclone.ui.settings.BackupScreen
import com.example.smsclone.ui.settings.FirstRunFlow
import com.example.smsclone.ui.reminders.NewReminderScreen
import com.example.smsclone.ui.conversation.QuickRepliesScreen
import com.example.smsclone.ui.conversation.QuickRepliesViewModel
import com.example.smsclone.data.settings.FontSize
import androidx.compose.runtime.collectAsState
import com.example.smsclone.ui.theme.AppTheme
import kotlinx.coroutines.launch

data class AppState(val isDefaultSmsApp: Boolean = false, val notificationsEnabled: Boolean = true)

sealed class NavRequest {
    data class Thread(val family: String, val focusSmsId: Long = -1, val typeNow: Boolean = false) : NavRequest()
    data class Compose(val to: String, val body: String) : NavRequest()
    data object Reminders : NavRequest()
    data object Backup : NavRequest()
}

class MainActivity : ComponentActivity() {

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
            val prefs = loaded ?: com.example.smsclone.data.settings.Settings.Prefs()
            val scale = when (prefs.fontSize) { FontSize.SMALL -> 0.9f; FontSize.LARGE -> 1.15f; else -> 1f }
            AppTheme(theme = prefs.theme, useSystemTheme = prefs.useSystemTheme, fontScale = scale) { AppNav(loaded?.firstRunDone) }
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
                if (com.example.smsclone.domain.Sims.dualSlots(this@MainActivity)) add(Manifest.permission.READ_PHONE_STATE)
            }.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
            Graph.scope.launch { Graph.ingest.fullSync() }
        }
        Graph.scope.launch { NotificationHealth.recheck(this@MainActivity, Graph.settings) }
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
                val fvm: com.example.smsclone.ui.finance.FinanceViewModel = viewModel()
                com.example.smsclone.ui.finance.FinanceAccountScreen(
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
            composable("settings/backup") { val pvm: PrefsViewModel = viewModel(); BackupScreen(pvm, onBack = { nav.popBackStack() }) }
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
            composable("bin") { val bvm: com.example.smsclone.ui.lists.BinViewModel = viewModel(); com.example.smsclone.ui.lists.BinScreen(bvm, onBack = { nav.popBackStack() }) }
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
        const val ACTION_OPEN_THREAD = "com.example.smsclone.OPEN_THREAD"
        const val ACTION_OPEN_REMINDERS = "com.example.smsclone.OPEN_REMINDERS"
        const val ACTION_OPEN_BACKUP = "com.example.smsclone.OPEN_BACKUP"
        const val EXTRA_FAMILY = "family"
        const val EXTRA_SMS_ID = "sms_id"
        /** With [ACTION_OPEN_THREAD]: open with the keyboard up (the notification's Text button). */
        const val EXTRA_TYPE = "type_now"
    }
}
