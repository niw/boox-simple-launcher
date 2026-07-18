package at.niw.simplelauncher

import android.content.Context

class SettingsRepository(context: Context) {
    private companion object {
        const val PREFERENCES_NAME = "settings"
        const val KEY_HIDDEN_APP_IDS = "hidden_app_ids"
    }

    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    // NOTE: Remembers which apps are hidden from the home screen, so every app not in the
    // set is shown and newly installed apps appear on their own.
    var hiddenAppIds: Set<String>
        get() = preferences.getStringSet(KEY_HIDDEN_APP_IDS, emptySet()) ?: emptySet()
        private set(value) {
            preferences.edit().putStringSet(KEY_HIDDEN_APP_IDS, value.toSet()).apply()
        }

    fun setAppHidden(id: String, hidden: Boolean) {
        hiddenAppIds = if (hidden) hiddenAppIds + id else hiddenAppIds - id
    }

    // NOTE: Drop hidden IDs whose app is no longer installed so the set never keeps stale
    // entries. Pass the current installed app IDs.
    fun pruneHiddenAppIds(installedAppIds: Set<String>) {
        val hidden = hiddenAppIds
        val pruned = hidden.intersect(installedAppIds)
        if (pruned.size != hidden.size) {
            hiddenAppIds = pruned
        }
    }
}
