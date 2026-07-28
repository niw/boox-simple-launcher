package at.niw.simplelauncher

import android.content.Context

class SettingsRepository(context: Context) {
    private companion object {
        const val PREFERENCES_NAME = "settings"
        const val KEY_HIDDEN_APP_IDS = "hidden_app_ids"
        const val KEY_MONOCHROME_ICONS = "monochrome_icons"
        const val KEY_CIRCLE_ICONS = "circle_icons"
        const val KEY_ICON_BORDER = "icon_border"
        const val KEY_ICON_PADDING = "icon_padding"
        // One entry per app, keyed by this prefix followed by the app ID.
        const val KEY_ICON_THRESHOLD_PREFIX = "icon_threshold."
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

    var monochromeIcons: Boolean
        get() = preferences.getBoolean(KEY_MONOCHROME_ICONS, false)
        set(value) {
            preferences.edit().putBoolean(KEY_MONOCHROME_ICONS, value).apply()
        }

    var circleIcons: Boolean
        get() = preferences.getBoolean(KEY_CIRCLE_ICONS, false)
        set(value) {
            preferences.edit().putBoolean(KEY_CIRCLE_ICONS, value).apply()
        }

    var iconBorder: Boolean
        get() = preferences.getBoolean(KEY_ICON_BORDER, false)
        set(value) {
            preferences.edit().putBoolean(KEY_ICON_BORDER, value).apply()
        }

    var iconPadding: Boolean
        get() = preferences.getBoolean(KEY_ICON_PADDING, true)
        set(value) {
            preferences.edit().putBoolean(KEY_ICON_PADDING, value).apply()
        }

    // NOTE: Holds only the thresholds the user picked by hand. An app without an entry gets
    // the one measured from its own icon.
    val iconThresholds: Map<String, Int>
        get() = buildMap {
            preferences.all.forEach { (key, value) ->
                if (key.startsWith(KEY_ICON_THRESHOLD_PREFIX) && value is Int) {
                    put(key.removePrefix(KEY_ICON_THRESHOLD_PREFIX), value)
                }
            }
        }

    fun setIconThreshold(id: String, threshold: Int?) {
        val key = KEY_ICON_THRESHOLD_PREFIX + id
        preferences.edit().apply {
            if (threshold == null) {
                remove(key)
            } else {
                putInt(key, threshold)
            }
        }.apply()
    }

    fun setAppHidden(id: String, hidden: Boolean) {
        hiddenAppIds = if (hidden) hiddenAppIds + id else hiddenAppIds - id
    }

    // NOTE: Drop the per app settings whose app is no longer installed so nothing stale is
    // kept. Pass the current installed app IDs.
    fun pruneRemovedApps(installedAppIds: Set<String>) {
        val hidden = hiddenAppIds
        val prunedHidden = hidden.intersect(installedAppIds)
        if (prunedHidden.size != hidden.size) {
            hiddenAppIds = prunedHidden
        }
        val removedIds = iconThresholds.keys - installedAppIds
        if (removedIds.isNotEmpty()) {
            preferences.edit().apply {
                removedIds.forEach { id ->
                    remove(KEY_ICON_THRESHOLD_PREFIX + id)
                }
            }.apply()
        }
    }
}
