package com.myplayer.app.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.myplayer.app.tv.isTelevisionDevice

/**
 * Switches the Android launcher icon between the Original and Crimson themes via
 * `<activity-alias>` components declared in AndroidManifest.xml.
 */
object AppIconManager {

    internal const val ALIAS_DEFAULT_SUFFIX = ".MainActivityDefault"
    internal const val ALIAS_CRIMSON_SUFFIX = ".MainActivityCrimson"

    /**
     * Computes `(newDefaultState, newCrimsonState)` needed for [theme], or `(null, null)` if the
     * launcher aliases already match. PackageManager returns `COMPONENT_ENABLED_STATE_DEFAULT` before
     * any explicit toggle, which mirrors each alias's `android:enabled` manifest attribute.
     */
    internal fun computeTogglePlan(
        theme: AppUiTheme,
        defaultState: Int,
        crimsonState: Int
    ): Pair<Int?, Int?> {
        val wantCrimson = theme == AppUiTheme.CRIMSON_POSTER
        val defaultCurrentlyEnabled =
            defaultState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                defaultState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val crimsonCurrentlyEnabled =
            crimsonState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        val targetDefault = when {
            !wantCrimson && !defaultCurrentlyEnabled -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            wantCrimson && defaultCurrentlyEnabled -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else -> null
        }
        val targetCrimson = when {
            wantCrimson && !crimsonCurrentlyEnabled -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            !wantCrimson && crimsonCurrentlyEnabled -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else -> null
        }
        return targetDefault to targetCrimson
    }

    fun syncForTheme(context: Context, theme: AppUiTheme) {
        if (isTelevisionDevice(context)) return
        runCatching {
            val pm = context.packageManager
            val defaultAlias = ComponentName(context.packageName, context.packageName + ALIAS_DEFAULT_SUFFIX)
            val crimsonAlias = ComponentName(context.packageName, context.packageName + ALIAS_CRIMSON_SUFFIX)

            val (newDefault, newCrimson) = computeTogglePlan(
                theme = theme,
                defaultState = pm.getComponentEnabledSetting(defaultAlias),
                crimsonState = pm.getComponentEnabledSetting(crimsonAlias)
            )
            if (newDefault == null && newCrimson == null) return

            // Enable the newly active alias before disabling the old one so a launcher entry always exists.
            if (theme == AppUiTheme.CRIMSON_POSTER) {
                if (newCrimson != null) {
                    pm.setComponentEnabledSetting(crimsonAlias, newCrimson, PackageManager.DONT_KILL_APP)
                }
                if (newDefault != null) {
                    pm.setComponentEnabledSetting(defaultAlias, newDefault, PackageManager.DONT_KILL_APP)
                }
            } else {
                if (newDefault != null) {
                    pm.setComponentEnabledSetting(defaultAlias, newDefault, PackageManager.DONT_KILL_APP)
                }
                if (newCrimson != null) {
                    pm.setComponentEnabledSetting(crimsonAlias, newCrimson, PackageManager.DONT_KILL_APP)
                }
            }
        }.onFailure { err ->
            Log.w("AppIconManager", "Failed to sync launcher icon: ${err.message}")
        }
    }
}
