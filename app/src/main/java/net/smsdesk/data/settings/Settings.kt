package net.smsdesk.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import net.smsdesk.domain.OldSmsRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.prefs: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Saved theme names. "classic" is Teal and "midnight" is Dark teal: the names stay so a saved choice (and a backup)
 * keeps meaning the same thing. 0.3's "teal" and any unknown name read as Teal (`colorsOf`).
 */
object ThemeName {
    const val CLASSIC = "classic"; const val PLUM = "plum"; const val ROSE = "rose"; const val APRICOT = "apricot"
    const val MIDNIGHT = "midnight"; const val GRAPHITE = "graphite"; const val INDIGO = "indigo"; const val PURPLE = "purple"; const val BLACK = "black"
    val LIGHT = listOf(CLASSIC, PLUM, ROSE, APRICOT)
    val DARK = listOf(MIDNIGHT, GRAPHITE, INDIGO, PURPLE, BLACK)
    val ALL = LIGHT + DARK
    fun isDark(name: String) = name in DARK
}
object FontSize { const val SMALL = "small"; const val NORMAL = "normal"; const val LARGE = "large"; val ALL = listOf(SMALL, NORMAL, LARGE) }
object SwipeAction { const val NONE = "none"; const val MARK_READ = "mark_read"; const val MARK_UNREAD = "mark_unread"; const val MOVE_TO = "move_to"; const val ARCHIVE = "archive"; const val DELETE = "delete"
    val ALL = listOf(NONE, MARK_READ, MARK_UNREAD, MOVE_TO, ARCHIVE, DELETE) }
object AutoBackup { const val OFF = "off"; const val DAILY = "daily"; const val WEEKLY = "weekly"; val ALL = listOf(OFF, DAILY, WEEKLY) }
object DefaultFolder { const val LAST = "last"; val ALL = listOf(LAST, "personal", "finance", "transactions", "promotions") }
/** S28: what a compose to several people does. Bulk: one thread per person (one SMS each). Chat: one group thread. */
object GroupMode { const val BULK = "bulk"; const val CHAT = "chat"; val ALL = listOf(CHAT, BULK) }
val RETENTION_CHOICES = listOf(0, 7, 30, 90)

/** User preferences. One DataStore, one flow of the whole bag plus typed setters. */
class Settings(private val context: Context) {

    data class Notify(
        val personal: Boolean = true,
        val promotions: Boolean = true,
        val otp: Boolean = true,
        val reminders: Boolean = true,
        val wakeScreen: Boolean = false,
    )

    data class Prefs(
        val theme: String = ThemeName.CLASSIC,
        val useSystemTheme: Boolean = true,
        /** Following the system: the light theme by day and the dark one at night. */
        val dayTheme: String = ThemeName.CLASSIC,
        val nightTheme: String = ThemeName.MIDNIGHT,
        val quickRepliesOn: Boolean = true,
        val signature: String = "",
        val defaultFolder: String = DefaultFolder.LAST,
        val lastFolder: String = "personal",
        val fontSize: String = FontSize.NORMAL,
        val use24h: Boolean = false,
        val changeTabsOnSwipe: Boolean = true,
        val swipeLeft: String = SwipeAction.MARK_READ,
        val swipeRight: String = SwipeAction.MOVE_TO,
        /** A swipe-delete asks first; off, the chat goes straight to the Recycle bin with an Undo. */
        val confirmSwipeDelete: Boolean = true,
        val deleteOtpAfterDays: Int = 0,
        val deletePromoAfterDays: Int = 0,
        val deleteBlockedAfterDays: Int = 0,
        /** Clear old messages: off until the user confirms. Which tabs (categories) and how old, in months (3, 6 or 12). */
        val clearOldOn: Boolean = false,
        val clearOldTabs: Set<String> = OldSmsRule.DEFAULT_TABS,
        val clearOldMonths: Int = OldSmsRule.DEFAULT_MONTHS,
        val autoBackup: String = AutoBackup.OFF,
        val backupFolderUri: String = "",
        val lastBackupAt: Long = 0,
        val lastBackupBytes: Long = 0,
        val lastBackupErrorAt: Long = 0,
        val lastBackupError: String = "",
        val firstRunDone: Boolean = false,
        val unreadOnly: Boolean = false,
        val groupMode: String = GroupMode.BULK,
        val classicLayout: Boolean = false,
        /** Finance: amounts shown, or masked for when someone is looking over your shoulder. */
        val financeShowBalance: Boolean = true,
    )

    val notify: Flow<Notify> = context.prefs.data.map { p ->
        Notify(
            personal = p[NOTIFY_PERSONAL] ?: true,
            promotions = p[NOTIFY_PROMOTIONS] ?: true,
            otp = p[NOTIFY_OTP] ?: true,
            reminders = p[NOTIFY_REMINDERS] ?: true,
            wakeScreen = p[WAKE_SCREEN] ?: false,
        )
    }

    val prefs: Flow<Prefs> = context.prefs.data.map { p ->
        Prefs(
            theme = p[THEME] ?: ThemeName.CLASSIC,
            useSystemTheme = p[USE_SYSTEM_THEME] ?: true,
            // Before 0.4.1 there was one pick: it carries over to the half of the day it belongs to.
            dayTheme = p[THEME_DAY] ?: p[THEME]?.takeIf { it in ThemeName.LIGHT } ?: ThemeName.CLASSIC,
            nightTheme = p[THEME_NIGHT] ?: p[THEME]?.takeIf { ThemeName.isDark(it) } ?: ThemeName.MIDNIGHT,
            quickRepliesOn = p[QUICK_REPLIES_ON] ?: true,
            signature = p[SIGNATURE] ?: "",
            defaultFolder = p[DEFAULT_FOLDER] ?: DefaultFolder.LAST,
            lastFolder = p[LAST_FOLDER] ?: "personal",
            fontSize = p[FONT_SIZE] ?: FontSize.NORMAL,
            use24h = p[USE_24H] ?: false,
            changeTabsOnSwipe = p[CHANGE_TABS_ON_SWIPE] ?: true,
            swipeLeft = p[SWIPE_LEFT] ?: SwipeAction.MARK_READ,
            swipeRight = p[SWIPE_RIGHT] ?: SwipeAction.MOVE_TO,
            confirmSwipeDelete = p[CONFIRM_SWIPE_DELETE] ?: true,
            deleteOtpAfterDays = p[DELETE_OTP_DAYS] ?: 0,
            deletePromoAfterDays = p[DELETE_PROMO_DAYS] ?: 0,
            deleteBlockedAfterDays = p[DELETE_BLOCKED_DAYS] ?: 0,
            clearOldOn = p[CLEAR_OLD_ON] ?: false,
            clearOldTabs = p[CLEAR_OLD_TABS]?.let(OldSmsRule::cleanTabs) ?: OldSmsRule.DEFAULT_TABS,
            clearOldMonths = OldSmsRule.cleanMonths(p[CLEAR_OLD_MONTHS]),
            autoBackup = p[AUTO_BACKUP] ?: AutoBackup.OFF,
            backupFolderUri = p[BACKUP_FOLDER] ?: "",
            lastBackupAt = p[LAST_BACKUP_AT] ?: 0L,
            lastBackupBytes = p[LAST_BACKUP_BYTES] ?: 0L,
            lastBackupErrorAt = p[LAST_BACKUP_ERROR_AT] ?: 0L,
            lastBackupError = p[LAST_BACKUP_ERROR] ?: "",
            firstRunDone = p[FIRST_RUN_DONE] ?: false,
            unreadOnly = p[UNREAD_ONLY] ?: false,
            groupMode = p[GROUP_MODE] ?: GroupMode.BULK,
            classicLayout = p[CLASSIC_LAYOUT] ?: false,
            financeShowBalance = p[FINANCE_SHOW_BALANCE] ?: true,
        )
    }

    val unreadOnly: Flow<Boolean> = prefs.map { it.unreadOnly }

    /** Fix #1: the last message that should have alerted and did not, and why. Cleared by the next clean arrival or by the user. */
    data class MissedAlert(val problem: String, val channel: String, val from: String, val at: Long)

    val missedAlert: Flow<MissedAlert?> = context.prefs.data.map { p ->
        p[MISSED_PROBLEM]?.let { MissedAlert(it, p[MISSED_CHANNEL] ?: "", p[MISSED_FROM] ?: "", p[MISSED_AT] ?: 0L) }
    }

    suspend fun setMissedAlert(a: MissedAlert) {
        context.prefs.edit { it[MISSED_PROBLEM] = a.problem; it[MISSED_CHANNEL] = a.channel; it[MISSED_FROM] = a.from; it[MISSED_AT] = a.at }
    }

    suspend fun clearMissedAlert() {
        context.prefs.edit { it.remove(MISSED_PROBLEM); it.remove(MISSED_CHANNEL); it.remove(MISSED_FROM); it.remove(MISSED_AT) }
    }

    suspend fun notifyNow(): Notify = notify.first()
    suspend fun prefsNow(): Prefs = prefs.first()

    suspend fun setNotifyPersonal(on: Boolean) = set(NOTIFY_PERSONAL, on)
    suspend fun setNotifyPromotions(on: Boolean) = set(NOTIFY_PROMOTIONS, on)
    suspend fun setNotifyOtp(on: Boolean) = set(NOTIFY_OTP, on)
    suspend fun setNotifyReminders(on: Boolean) = set(NOTIFY_REMINDERS, on)
    suspend fun setUnreadOnly(on: Boolean) = set(UNREAD_ONLY, on)
    suspend fun setWakeScreen(on: Boolean) = set(WAKE_SCREEN, on)
    suspend fun setGroupMode(v: String) = set(GROUP_MODE, v)
    suspend fun setClassicLayout(on: Boolean) = set(CLASSIC_LAYOUT, on)
    suspend fun setFinanceShowBalance(on: Boolean) = set(FINANCE_SHOW_BALANCE, on)

    suspend fun setTheme(v: String) = set(THEME, v)
    suspend fun setDayTheme(v: String) = set(THEME_DAY, v)
    suspend fun setNightTheme(v: String) = set(THEME_NIGHT, v)
    suspend fun setUseSystemTheme(on: Boolean) = set(USE_SYSTEM_THEME, on)
    suspend fun setQuickRepliesOn(on: Boolean) = set(QUICK_REPLIES_ON, on)
    suspend fun setSignature(v: String) = set(SIGNATURE, v)
    suspend fun setDefaultFolder(v: String) = set(DEFAULT_FOLDER, v)
    suspend fun setLastFolder(v: String) = set(LAST_FOLDER, v)
    suspend fun setFontSize(v: String) = set(FONT_SIZE, v)
    suspend fun setUse24h(on: Boolean) = set(USE_24H, on)
    suspend fun setChangeTabsOnSwipe(on: Boolean) = set(CHANGE_TABS_ON_SWIPE, on)
    suspend fun setConfirmSwipeDelete(on: Boolean) = set(CONFIRM_SWIPE_DELETE, on)
    suspend fun setSwipeLeft(v: String) = set(SWIPE_LEFT, v)
    suspend fun setSwipeRight(v: String) = set(SWIPE_RIGHT, v)
    suspend fun setDeleteOtpAfterDays(v: Int) = set(DELETE_OTP_DAYS, v)
    suspend fun setDeletePromoAfterDays(v: Int) = set(DELETE_PROMO_DAYS, v)
    suspend fun setDeleteBlockedAfterDays(v: Int) = set(DELETE_BLOCKED_DAYS, v)
    /** One edit, so the rule never runs with a half-saved choice. */
    suspend fun setClearOld(on: Boolean, tabs: Set<String>, months: Int) {
        context.prefs.edit { it[CLEAR_OLD_ON] = on; it[CLEAR_OLD_TABS] = OldSmsRule.cleanTabs(tabs); it[CLEAR_OLD_MONTHS] = OldSmsRule.cleanMonths(months) }
    }
    suspend fun setAutoBackup(v: String) = set(AUTO_BACKUP, v)
    suspend fun setBackupFolderUri(v: String) = set(BACKUP_FOLDER, v)
    suspend fun setLastBackup(at: Long, bytes: Long) {
        context.prefs.edit { it[LAST_BACKUP_AT] = at; it[LAST_BACKUP_BYTES] = bytes; it.remove(LAST_BACKUP_ERROR_AT); it.remove(LAST_BACKUP_ERROR) }
    }
    suspend fun setBackupError(at: Long, reason: String) { context.prefs.edit { it[LAST_BACKUP_ERROR_AT] = at; it[LAST_BACKUP_ERROR] = reason } }
    suspend fun setFirstRunDone(on: Boolean) = set(FIRST_RUN_DONE, on)

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) { context.prefs.edit { it[key] = value } }

    /**
     * Backup v3: the user's choices, by DataStore key name. Only keys the user set are written. Left out on purpose: the
     * backup folder and auto-backup mode (a folder grant belongs to this install), the last-backup and missed-alert
     * records, and first-run (a new install still asks for the SMS role).
     */
    suspend fun exportChoices(): JSONObject {
        val p = context.prefs.data.first()
        val out = JSONObject()
        for (key in BOOL_CHOICES + INT_CHOICES + STRING_CHOICES + SET_CHOICES) {
            val v = p[key] ?: continue
            out.put(key.name, if (v is Set<*>) JSONArray(v.toList()) else v)
        }
        return out
    }

    /** Writes back what [exportChoices] wrote, in one edit. Unknown names and wrong types are skipped. */
    suspend fun importChoices(json: JSONObject) {
        context.prefs.edit { e ->
            for (k in BOOL_CHOICES) if (json.opt(k.name) is Boolean) e[k] = json.getBoolean(k.name)
            for (k in INT_CHOICES) if (json.opt(k.name) is Number) e[k] = json.getInt(k.name)
            for (k in STRING_CHOICES) if (json.opt(k.name) is String) e[k] = json.getString(k.name)
            for (k in SET_CHOICES) json.optJSONArray(k.name)?.let { a -> e[k] = (0 until a.length()).map { a.getString(it) }.toSet() }
        }
    }

    private companion object {
        val NOTIFY_PERSONAL = booleanPreferencesKey("notify_default")
        val NOTIFY_PROMOTIONS = booleanPreferencesKey("notify_promo")
        val NOTIFY_OTP = booleanPreferencesKey("notify_otp")
        val NOTIFY_REMINDERS = booleanPreferencesKey("notify_reminder")
        val UNREAD_ONLY = booleanPreferencesKey("unread_only")
        val THEME = stringPreferencesKey("theme")
        val THEME_DAY = stringPreferencesKey("theme_day")
        val THEME_NIGHT = stringPreferencesKey("theme_night")
        val USE_SYSTEM_THEME = booleanPreferencesKey("use_system_theme")
        val QUICK_REPLIES_ON = booleanPreferencesKey("quick_replies_on")
        val SIGNATURE = stringPreferencesKey("signature")
        val DEFAULT_FOLDER = stringPreferencesKey("default_folder")
        val LAST_FOLDER = stringPreferencesKey("last_folder")
        val FONT_SIZE = stringPreferencesKey("font_size")
        val USE_24H = booleanPreferencesKey("use_24h")
        val CHANGE_TABS_ON_SWIPE = booleanPreferencesKey("change_tabs_on_swipe")
        val CONFIRM_SWIPE_DELETE = booleanPreferencesKey("confirm_swipe_delete")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val DELETE_OTP_DAYS = intPreferencesKey("delete_otp_after_days")
        val DELETE_PROMO_DAYS = intPreferencesKey("delete_promo_after_days")
        val DELETE_BLOCKED_DAYS = intPreferencesKey("delete_blocked_after_days")
        val CLEAR_OLD_ON = booleanPreferencesKey("clear_old_on")
        val CLEAR_OLD_TABS = stringSetPreferencesKey("clear_old_tabs")
        val CLEAR_OLD_MONTHS = intPreferencesKey("clear_old_months")
        val AUTO_BACKUP = stringPreferencesKey("auto_backup")
        val BACKUP_FOLDER = stringPreferencesKey("backup_folder_uri")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val LAST_BACKUP_BYTES = longPreferencesKey("last_backup_bytes")
        val LAST_BACKUP_ERROR_AT = longPreferencesKey("last_backup_error_at")
        val LAST_BACKUP_ERROR = stringPreferencesKey("last_backup_error")
        val FIRST_RUN_DONE = booleanPreferencesKey("first_run_done")
        val WAKE_SCREEN = booleanPreferencesKey("wake_screen")
        val GROUP_MODE = stringPreferencesKey("group_mode")
        val CLASSIC_LAYOUT = booleanPreferencesKey("classic_layout")
        val FINANCE_SHOW_BALANCE = booleanPreferencesKey("finance_show_balance")
        val MISSED_PROBLEM = stringPreferencesKey("missed_alert_problem")
        val MISSED_CHANNEL = stringPreferencesKey("missed_alert_channel")
        val MISSED_FROM = stringPreferencesKey("missed_alert_from")
        val MISSED_AT = longPreferencesKey("missed_alert_at")

        /** What goes into a backup (see [exportChoices]). A new user setting belongs in one of these lists. */
        val BOOL_CHOICES = listOf(
            NOTIFY_PERSONAL, NOTIFY_PROMOTIONS, NOTIFY_OTP, NOTIFY_REMINDERS, UNREAD_ONLY, USE_SYSTEM_THEME, QUICK_REPLIES_ON,
            USE_24H, CHANGE_TABS_ON_SWIPE, CONFIRM_SWIPE_DELETE, CLEAR_OLD_ON, WAKE_SCREEN, CLASSIC_LAYOUT, FINANCE_SHOW_BALANCE,
        )
        val INT_CHOICES = listOf(DELETE_OTP_DAYS, DELETE_PROMO_DAYS, DELETE_BLOCKED_DAYS, CLEAR_OLD_MONTHS)
        val STRING_CHOICES = listOf(THEME, THEME_DAY, THEME_NIGHT, SIGNATURE, DEFAULT_FOLDER, LAST_FOLDER, FONT_SIZE, SWIPE_LEFT, SWIPE_RIGHT, GROUP_MODE)
        val SET_CHOICES = listOf(CLEAR_OLD_TABS)
    }
}
