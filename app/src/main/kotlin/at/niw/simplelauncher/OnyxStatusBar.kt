package at.niw.simplelauncher

import android.app.Activity
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass

// NOTE: BOOX firmware only draws dark status bar icons (on a white bar) when
// DecorView.forceLightStatusBar() is true, which for a non-system app means the app's
// EAC paintConfig has enable=true and fillContrast>0. That config is read from a cache
// local to this process (EInkHelper.getReadOnlyAppConfig()), pushed by the OEC service.
// Mutating the cached objects flips forceLightStatusBar() without writing anything the
// user can see or reset in the EAC panel, and without touching the real EPD rendering
// (which reads the service-side config). Nothing is persisted; it is re-applied on
// resume. All of this is BOOX-specific and no-ops on other devices.
// See boox_note_air_5c_firmware_test/docs/2026-07-05-status-bar-icon-color.md.
object OnyxStatusBar {
    private const val TAG = "OnyxStatusBar"

    // NOTE: Only android.onyx.* hidden members are exempted, nothing broader.
    private const val EXEMPT_PREFIX = "Landroid/onyx"

    private var exempted = false

    fun ensureDarkIcons(activity: Activity) {
        try {
            if (!exempted) {
                exempted = exemptOnyxHiddenApi()
            }
            if (exempted) {
                applyPaintConfig(activity)
            }
        } catch (exception: Exception) {
            Log.i(TAG, "ensureDarkIcons failed", exception)
        }
    }

    private fun applyPaintConfig(activity: Activity) {
        val einkHelper = Class.forName("android.onyx.optimization.EInkHelper")
        val serviceReady = einkHelper.getMethod("isServiceReady").invoke(null) as Boolean
        val enabled = einkHelper.getMethod("isEnable").invoke(null) as Boolean
        if (!serviceReady || !enabled) {
            Log.i(TAG, "EAC not active yet (serviceReady=$serviceReady enable=$enabled)")
            return
        }

        val appConfig = einkHelper.getDeclaredMethod("getReadOnlyAppConfig")
            .apply { isAccessible = true }
            .invoke(null) ?: return
        val appConfigClass = appConfig.javaClass

        // NOTE: EInkHelper.getPaintConfig() returns a disabled config unless the app
        // config itself is enabled and supports EAC, so flip those too.
        appConfigClass.getMethod("setEnable", java.lang.Boolean.TYPE).invoke(appConfig, true)
        appConfigClass.getMethod("setSupportEAC", java.lang.Boolean.TYPE).invoke(appConfig, true)

        val activityConfigs = buildList {
            appConfigClass.getMethod("getGlobalActivityConfig").invoke(appConfig)?.let { add(it) }
            (appConfigClass.getMethod("getActivityConfigMap").invoke(appConfig) as? Map<*, *>)
                ?.values
                ?.forEach { if (it != null) add(it) }
        }
        for (activityConfig in activityConfigs) {
            val paintConfig = activityConfig.javaClass.getMethod("getPaintConfig")
                .invoke(activityConfig) ?: continue
            val paintConfigClass = paintConfig.javaClass
            paintConfigClass.getMethod("setEnable", java.lang.Boolean.TYPE)
                .invoke(paintConfig, true)
            paintConfigClass.getMethod("setFillEAC", java.lang.Boolean.TYPE)
                .invoke(paintConfig, true)
            paintConfigClass.getMethod("setFillContrast", Integer.TYPE)
                .invoke(paintConfig, 1)
        }

        activity.window.decorView.requestApplyInsets()
        Log.i(TAG, "Applied EAC paint config (${activityConfigs.size} activity configs)")
    }

    // NOTE: Reaching android.onyx hidden members needs a hidden-API exemption. Android
    // 15 blocks the reflection-only route (VMRuntime.setHiddenApiExemptions is itself
    // hidden and invisible to reflection), so HiddenApiBypass is required.
    private fun exemptOnyxHiddenApi(): Boolean {
        return try {
            HiddenApiBypass.addHiddenApiExemptions(EXEMPT_PREFIX)
        } catch (exception: Exception) {
            Log.i(TAG, "Hidden API exemption failed", exception)
            false
        }
    }
}
