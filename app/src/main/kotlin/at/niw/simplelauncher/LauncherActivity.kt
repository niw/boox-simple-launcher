package at.niw.simplelauncher

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.ContextMenu
import android.view.MenuItem
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.addCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.roundToInt

class LauncherActivity : AppCompatActivity() {
    private companion object {
        // Matches the icon size in li_app.xml.
        const val ICON_WIDTH_DP = 76
    }

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var adapter: AppPageAdapter
    private lateinit var appPager: ViewPager2
    private lateinit var pageIndicator: LinearLayout

    // NOTE: Cached here so onResume only re-applies the page filter instead of
    // re-querying PackageManager and reloading every icon on every return to home.
    private var appInfoList: List<AppInfo> = emptyList()

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // An app update temporarily removes the old package before adding its
            // replacement. Pruning now would forget that the app was hidden.
            if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            ) {
                return
            }
            reloadApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_launcher)

        settingsRepository = SettingsRepository(this)

        adapter = AppPageAdapter(
            columns = resources.getInteger(R.integer.grid_columns),
            rows = resources.getInteger(R.integer.grid_rows),
            onClick = { appInfo ->
                appInfo.launch(this)
            },
            onLongClick = { appInfo, anchorView ->
                showAppMenu(appInfo, anchorView)
            },
            // NOTE: Long press on an empty page area shows the launcher context menu.
            onPageCreated = { page ->
                registerForContextMenu(page)
            },
        )

        // NOTE: Space the columns evenly from the screen edges, and give the first row
        // the same gap from the screen top. The framework insets the pager by the status
        // bar, so the top padding subtracts that inset (read from the window metrics,
        // which unlike the view insets are available before layout).
        val columnMargin = evenColumnMargin(resources.displayMetrics.widthPixels)
        adapter.setPagePadding(columnMargin, (columnMargin * 2 - statusBarInset()).coerceAtLeast(0))

        appPager = findViewById(R.id.appPager)
        appPager.adapter = adapter
        appPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updatePageIndicator()
            }
        })
        // NOTE: Cancel the sliding animation by pinning each page in place and
        // flipping visibility at the halfway point, which avoids ghosting on e-ink.
        appPager.setPageTransformer { page, position ->
            page.translationX = -position * page.width
            page.alpha = if (position > -0.5f && position <= 0.5f) 1.0f else 0.0f
        }

        pageIndicator = findViewById(R.id.pageIndicator)

        // NOTE: Back must not close the home screen.
        onBackPressedDispatcher.addCallback(this) {
        }

        val intentFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageChangeReceiver, intentFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(packageChangeReceiver, intentFilter)
        }

        reloadApps()
    }

    // NOTE: Pressing home while already on the home screen re-delivers the intent
    // to this singleTask activity. Jump back to the first page like regular launchers.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        appPager.setCurrentItem(0, false)
    }

    override fun onCreateContextMenu(
        menu: ContextMenu,
        view: View,
        menuInfo: ContextMenu.ContextMenuInfo?,
    ) {
        super.onCreateContextMenu(menu, view, menuInfo)
        menuInflater.inflate(R.menu.launcher, menu)
    }

    override fun onContextItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.launcherSettings -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            }
            else -> super.onContextItemSelected(item)
        }

    private fun showAppMenu(appInfo: AppInfo, anchorView: View) {
        PopupMenu(this, anchorView).apply {
            menuInflater.inflate(R.menu.app, menu)
            // The threshold only shows on icons that are actually drawn through it.
            menu.findItem(R.id.iconThreshold).isVisible = adapter.isBinarized(appInfo)
            setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    R.id.appInfo -> {
                        showApplicationDetailsSettings(appInfo.packageName)
                        true
                    }
                    R.id.iconThreshold -> {
                        showIconThresholdDialog(appInfo)
                        true
                    }
                    R.id.removeApp -> {
                        settingsRepository.setAppHidden(appInfo.id, true)
                        applyPageFilter()
                        true
                    }
                    else -> false
                }
            }
        }.show()
    }

    private fun showIconThresholdDialog(appInfo: AppInfo) {
        val view = layoutInflater.inflate(R.layout.dialog_icon_threshold, null)
        val valueLabel = view.findViewById<TextView>(R.id.thresholdValue)
        val seekBar = view.findViewById<SeekBar>(R.id.thresholdSeekBar)
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                valueLabel.text = getString(R.string.icon_threshold_value, progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {}

            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })
        seekBar.progress = adapter.iconThreshold(appInfo)
        valueLabel.text = getString(R.string.icon_threshold_value, seekBar.progress)

        AlertDialog.Builder(this)
            .setTitle(appInfo.label)
            .setView(view)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                applyIconThreshold(appInfo, seekBar.progress)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.icon_threshold_auto) { _, _ ->
                applyIconThreshold(appInfo, null)
            }
            .show()
    }

    private fun applyIconThreshold(appInfo: AppInfo, threshold: Int?) {
        settingsRepository.setIconThreshold(appInfo.id, threshold)
        adapter.setIconThresholds(settingsRepository.iconThresholds)
    }

    override fun onResume() {
        super.onResume()
        OnyxStatusBar.ensureDarkIcons(this)
        adapter.setWallpaperSupportsDarkText(wallpaperSupportsDarkText())
        adapter.setMonochromeIcons(settingsRepository.monochromeIcons)
        adapter.setCircleIcons(settingsRepository.circleIcons)
        adapter.setIconPadding(settingsRepository.iconPadding)
        adapter.setIconBorder(settingsRepository.iconBorder)
        adapter.setIconThresholds(settingsRepository.iconThresholds)
        applyPageFilter()
    }

    // NOTE: The EAC panel and other BOOX overlays cover the launcher without pausing it,
    // so re-apply the status bar config when focus returns, not only on resume. A config
    // push while the overlay was up can otherwise leave the icons white.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            OnyxStatusBar.ensureDarkIcons(this)
        }
    }

    private fun statusBarInset(): Int {
        return windowManager.currentWindowMetrics.windowInsets
            .getInsets(WindowInsets.Type.statusBars())
            .top
    }

    // NOTE: Horizontal padding so the columns are spaced evenly, i.e. the gap from the
    // screen edge to the outer icons equals the gap between icons (space-evenly), rather
    // than the half-gap that centering icons in equal columns would give.
    private fun evenColumnMargin(availableWidth: Int): Int {
        if (availableWidth <= 0) {
            return 0
        }
        val columns = resources.getInteger(R.integer.grid_columns)
        val iconWidth = ICON_WIDTH_DP * resources.displayMetrics.density
        val margin = (availableWidth - columns * iconWidth) / (2 * (columns + 1))
        return margin.roundToInt().coerceAtLeast(0)
    }

    private fun wallpaperSupportsDarkText(): Boolean {
        val wallpaperColors = try {
            WallpaperManager.getInstance(this).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        } catch (_: Exception) {
            null
        } ?: return false
        return wallpaperColors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
    }

    override fun onDestroy() {
        unregisterReceiver(packageChangeReceiver)
        super.onDestroy()
    }

    private fun reloadApps() {
        appInfoList = AppInfoList.create(this)
        settingsRepository.pruneRemovedApps(appInfoList.map { it.id }.toSet())
        applyPageFilter()
    }

    private fun applyPageFilter() {
        val hiddenAppIds = settingsRepository.hiddenAppIds
        adapter.submitList(appInfoList.filterNot { it.id in hiddenAppIds })
        updatePageIndicator()
    }

    private fun updatePageIndicator() {
        pageIndicator.removeAllViews()
        if (adapter.pageCount < 2) {
            return
        }
        val density = resources.displayMetrics.density
        val dotSize = (8 * density).roundToInt()
        val dotMargin = (6 * density).roundToInt()
        repeat(adapter.pageCount) { page ->
            val dot = View(this).apply {
                setBackgroundResource(
                    if (page == appPager.currentItem) {
                        R.drawable.dot_current_page
                    } else {
                        R.drawable.dot_page
                    }
                )
            }
            val layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                marginStart = dotMargin
                marginEnd = dotMargin
            }
            pageIndicator.addView(dot, layoutParams)
        }
    }
}
