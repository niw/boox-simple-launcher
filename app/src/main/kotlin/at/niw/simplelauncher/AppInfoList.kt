package at.niw.simplelauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import androidx.annotation.StringRes
import androidx.core.content.res.ResourcesCompat

object AppInfoList {
    private const val ONYX_LAUNCHER_PACKAGE = "com.onyx"

    private data class OnyxApp(
        @param:StringRes
        val labelResource: Int,
        val iconDrawableName: String,
        val intent: Intent,
    )

    // NOTE: BOOX built-in apps such as Notes, Library, Storage, Store, and Settings are
    // activities inside the stock launcher package `com.onyx` without MAIN/LAUNCHER
    // intent-filters, therefore invisible to the regular launcher query.
    // They are only reachable by these implicit intents, which are exported because
    // the stock launcher targets SDK 29.
    // The intents resolve to generic dispatcher activities whose loadIcon() yields the
    // launcher's own icon (Notes has none at all), so instead we load each app's real
    // icon by name (matching FunctionConfig.Function, `app_<function>`) from the
    // launcher package's own resources.
    private val onyxApps = listOf(
        OnyxApp(
            R.string.onyx_notes,
            "app_note",
            Intent("com.onyx.intent.action.MAIN_ACTIVITY").putExtra("json", """{"action":"OPEN_NOTE"}""")
        ),
        OnyxApp(R.string.onyx_library, "app_library", Intent("com.onyx.action.LIBRARY")),
        OnyxApp(R.string.onyx_storage, "app_storage", Intent("com.onyx.action.STORAGE")),
        OnyxApp(R.string.onyx_store, "app_shop", Intent("com.onyx.action.SHOP")),
        OnyxApp(R.string.onyx_settings, "app_setting", Intent("com.onyx.action.SETTING")),
    )

    fun create(context: Context): List<AppInfo> {
        val packageManager = context.packageManager

        val onyxResources = runCatching {
            packageManager.getResourcesForApplication(ONYX_LAUNCHER_PACKAGE)
        }.getOrNull()

        val onyxAppInfoList = onyxApps.mapNotNull { onyxApp ->
            val resolveInfo = packageManager.resolveActivity(
                onyxApp.intent,
                PackageManager.MATCH_DEFAULT_ONLY
            ) ?: return@mapNotNull null
            AppInfo(
                id = onyxApp.intent.toUri(0),
                label = context.getString(onyxApp.labelResource),
                icon = onyxResources?.loadDrawableByName(onyxApp.iconDrawableName)
                    ?: resolveInfo.loadIcon(packageManager),
                packageName = resolveInfo.activityInfo.packageName,
                intent = onyxApp.intent,
            )
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val appInfoList = packageManager.queryIntentActivities(launcherIntent, 0)
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .map { resolveInfo ->
                val componentName = ComponentName(
                    resolveInfo.activityInfo.packageName,
                    resolveInfo.activityInfo.name
                )
                AppInfo(
                    id = componentName.flattenToString(),
                    label = resolveInfo.loadLabel(packageManager).toString(),
                    icon = resolveInfo.loadIcon(packageManager),
                    packageName = componentName.packageName,
                    intent = Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(componentName),
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()

        return onyxAppInfoList + appInfoList
    }

    private fun Resources.loadDrawableByName(name: String): Drawable? {
        val resourceId = getIdentifier(name, "drawable", ONYX_LAUNCHER_PACKAGE)
        if (resourceId == 0) {
            return null
        }
        return ResourcesCompat.getDrawable(this, resourceId, null)
    }
}
