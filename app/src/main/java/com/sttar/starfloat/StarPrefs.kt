package com.sttar.starfloat

import android.content.Context

object StarPrefs {
    private const val PREFS = "starfloat_settings"
    private const val KEY_SELECTED = "selected_packages"
    private const val KEY_SERVICE = "service_enabled"

    fun selected(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_SELECTED, emptySet())
            ?.toSet()
            .orEmpty()
    }

    fun saveSelected(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SELECTED, packages.toSet())
            .apply()
    }

    fun serviceEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_SERVICE, false)
    }

    fun setServiceEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SERVICE, enabled)
            .apply()
    }
}
