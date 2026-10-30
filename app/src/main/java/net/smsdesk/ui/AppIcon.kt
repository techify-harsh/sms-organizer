package net.smsdesk.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Settings › Logo: which launcher entry is on. Each logo is an activity-alias of [HomeActivity]; switching enables
 * one and disables the other. The component state is the truth, so the choice is not saved or backed up (a restore
 * on a new phone would otherwise move the icon unasked).
 *
 * Side effects, told to the user before a switch: on some launchers (Samsung One UI among them) the icon is gone for
 * a few seconds, and an icon placed on the home screen or its long-press shortcuts can be removed.
 */
object AppIcon {
    const val TEAL = "teal"
    const val MONO = "mono"
    val ALL = listOf(TEAL, MONO)

    /** Class names, not the package: the debug build's package is net.smsdesk.debug, its classes stay net.smsdesk. */
    private const val TEAL_ALIAS = "net.smsdesk.ui.MainActivity"
    private const val MONO_ALIAS = "net.smsdesk.ui.LauncherMono"

    private fun component(context: Context, which: String) =
        ComponentName(context.packageName, if (which == MONO) MONO_ALIAS else TEAL_ALIAS)

    fun current(context: Context): String {
        val state = context.packageManager.getComponentEnabledSetting(component(context, MONO))
        return if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) MONO else TEAL
    }

    /** The new entry is enabled before the old one goes, so the app is never without a launcher icon. The app keeps running. */
    fun set(context: Context, which: String) {
        if (which !in ALL || which == current(context)) return
        val pm = context.packageManager
        val on = component(context, which)
        val off = component(context, if (which == MONO) TEAL else MONO)
        val flags = PackageManager.DONT_KILL_APP
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.setComponentEnabledSettings(
                listOf(
                    PackageManager.ComponentEnabledSetting(on, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags),
                    PackageManager.ComponentEnabledSetting(off, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags),
                ),
            )
        } else {
            pm.setComponentEnabledSetting(on, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags)
            pm.setComponentEnabledSetting(off, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags)
        }
    }
}
