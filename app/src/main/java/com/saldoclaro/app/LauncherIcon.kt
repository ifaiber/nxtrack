package com.saldoclaro.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.saldoclaro.domain.model.LogoBackground

internal fun Context.updateLauncherIcon(background: LogoBackground) {
    val aliases = mapOf(
        LogoBackground.PETROL to "LauncherPetrol", LogoBackground.NAVY to "LauncherNavy",
        LogoBackground.FOREST to "LauncherForest", LogoBackground.BURGUNDY to "LauncherBurgundy"
    )
    val manager = packageManager
    val namespace = MainActivity::class.java.name.substringBeforeLast('.')
    fun set(choice: LogoBackground, enabled: Boolean) {
        val component = ComponentName(packageName, "$namespace.${aliases.getValue(choice)}")
        val current = manager.getComponentEnabledSetting(component)
        val active = current == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && choice == LogoBackground.PETROL
        if (enabled != active) {
            val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            manager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
        }
    }
    set(background, true)
    aliases.keys.filterNot { it == background }.forEach { set(it, false) }
}
