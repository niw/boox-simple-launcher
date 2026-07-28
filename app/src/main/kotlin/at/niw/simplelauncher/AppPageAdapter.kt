package at.niw.simplelauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt

class AppPageAdapter(
    private val columns: Int,
    private val rows: Int,
    private val onClick: (AppInfo) -> Unit,
    private val onLongClick: (AppInfo, View) -> Unit,
    private val onPageCreated: (View) -> Unit,
) : RecyclerView.Adapter<AppPageAdapter.PageViewHolder>() {

    private companion object {
        // How steep the flip from white to black is, and the threshold used when an icon has
        // nothing to measure.
        const val BINARY_CONTRAST = 32.0f
        const val BINARY_THRESHOLD_FALLBACK = 128

        // Size the icon is rendered at to measure its threshold. Small keeps it cheap and the
        // histogram is not affected by the resolution.
        const val MEASURE_SIZE = 48

        // Pixels below this alpha are transparent enough to leave out of the histogram.
        const val MEASURE_MIN_ALPHA = 128

        // NOTE: A legacy icon is a square that has to fit inside the adaptive icon's round
        // safe zone, whose diameter is 2/3 of the canvas, so its side may be at most
        // 2 / (3 * sqrt(2)) of the canvas and the rest is split between the two insets.
        const val LEGACY_ICON_INSET = 0.264f

        // Matches the icon padding in li_app.xml.
        const val ICON_PADDING_DP = 6
    }

    private var pages = emptyList<List<AppInfo>>()

    private var monochromeIcons = false

    private var circleIcons = false

    private var iconBorder = false

    private var iconPadding = true

    // NOTE: Keyed by app id so the circular icon is rendered once instead of on every bind.
    private val shapedIcons = mutableMapOf<String, Drawable>()

    // The thresholds the user picked by hand, keyed by app id.
    private var iconThresholds = emptyMap<String, Int>()

    // NOTE: Thresholds measured from the icons, and the filter built for each threshold. Both
    // are keyed so the measuring and the matrix math happen once.
    private val measuredThresholds = mutableMapOf<String, Int>()
    private val binaryColorFilters = mutableMapOf<Int, ColorMatrixColorFilter>()

    // NOTE: When the wallpaper is bright enough for dark text, labels are black with a
    // white shadow, otherwise white with a black shadow. Follows the same signal the
    // system uses (WallpaperColors.HINT_SUPPORTS_DARK_TEXT).
    private var wallpaperSupportsDarkText = false

    // NOTE: Padding applied inside each page so the outer icons sit an even gap from the
    // screen edges. Applied here rather than on the activity's root because the framework
    // overwrites the root's padding with the window insets. The top padding matches the
    // side gap (edge to icon), which is twice the horizontal padding because centering an
    // icon in its column adds the other half.
    private var pageHorizontalPadding = 0
    private var pageTopPadding = 0

    val pageCount: Int
        get() = pages.size

    fun setPagePadding(horizontal: Int, top: Int) {
        if (pageHorizontalPadding != horizontal || pageTopPadding != top) {
            pageHorizontalPadding = horizontal
            pageTopPadding = top
            notifyDataSetChanged()
        }
    }

    fun submitList(appInfoList: List<AppInfo>) {
        // Keep one page available so its context menu can reopen launcher settings
        // after the user removes every app from the home screen.
        pages = appInfoList.chunked(columns * rows).ifEmpty { listOf(emptyList()) }
        shapedIcons.clear()
        measuredThresholds.clear()
        notifyDataSetChanged()
    }

    fun setWallpaperSupportsDarkText(value: Boolean) {
        if (wallpaperSupportsDarkText != value) {
            wallpaperSupportsDarkText = value
            notifyDataSetChanged()
        }
    }

    fun setMonochromeIcons(value: Boolean) {
        if (monochromeIcons != value) {
            monochromeIcons = value
            shapedIcons.clear()
            notifyDataSetChanged()
        }
    }

    fun setCircleIcons(value: Boolean) {
        if (circleIcons != value) {
            circleIcons = value
            shapedIcons.clear()
            notifyDataSetChanged()
        }
    }

    fun setIconBorder(value: Boolean) {
        if (iconBorder != value) {
            iconBorder = value
            notifyDataSetChanged()
        }
    }

    fun setIconPadding(value: Boolean) {
        if (iconPadding != value) {
            iconPadding = value
            notifyDataSetChanged()
        }
    }

    fun setIconThresholds(value: Map<String, Int>) {
        if (iconThresholds != value) {
            iconThresholds = value
            notifyDataSetChanged()
        }
    }

    // Whether the app is drawn through the threshold, which is what the menu entry offers.
    fun isBinarized(appInfo: AppInfo): Boolean =
        monochromeIcons && monochromeIcon(appInfo.icon) == null

    fun iconThreshold(appInfo: AppInfo): Int =
        iconThresholds[appInfo.id] ?: measuredThresholds.getOrPut(appInfo.id) {
            measureThreshold(appInfo.icon)
        }

    // NOTE: Otsu's method. Renders the icon small, builds a luminance histogram of the pixels
    // that are opaque enough to matter, and picks the threshold whose two sides are furthest
    // apart, which is the split that keeps the drawing readable rather than a fixed mid gray.
    private fun measureThreshold(icon: Drawable): Int {
        val bitmap = Bitmap.createBitmap(MEASURE_SIZE, MEASURE_SIZE, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, MEASURE_SIZE, MEASURE_SIZE)
        icon.draw(Canvas(bitmap))
        val pixels = IntArray(MEASURE_SIZE * MEASURE_SIZE)
        bitmap.getPixels(pixels, 0, MEASURE_SIZE, 0, 0, MEASURE_SIZE, MEASURE_SIZE)
        bitmap.recycle()

        val histogram = IntArray(256)
        var total = 0
        pixels.forEach { pixel ->
            if (Color.alpha(pixel) >= MEASURE_MIN_ALPHA) {
                val luminance = (
                    0.299f * Color.red(pixel) +
                        0.587f * Color.green(pixel) +
                        0.114f * Color.blue(pixel)
                    ).roundToInt().coerceIn(0, 255)
                histogram[luminance]++
                total++
            }
        }
        if (total == 0) {
            return BINARY_THRESHOLD_FALLBACK
        }

        val sum = histogram.withIndex().sumOf { (luminance, count) -> luminance.toLong() * count }
        var backgroundSum = 0L
        var backgroundCount = 0
        var bestVariance = -1.0
        var bestThreshold = BINARY_THRESHOLD_FALLBACK
        for (threshold in 0..255) {
            backgroundCount += histogram[threshold]
            if (backgroundCount == 0) {
                continue
            }
            val foregroundCount = total - backgroundCount
            if (foregroundCount == 0) {
                break
            }
            backgroundSum += threshold.toLong() * histogram[threshold]
            val backgroundMean = backgroundSum.toDouble() / backgroundCount
            val foregroundMean = (sum - backgroundSum).toDouble() / foregroundCount
            val difference = backgroundMean - foregroundMean
            val variance = backgroundCount.toDouble() * foregroundCount * difference * difference
            if (variance > bestVariance) {
                bestVariance = variance
                bestThreshold = threshold
            }
        }
        return bestThreshold
    }

    // NOTE: Drops the saturation and then applies a steep ramp around the threshold, so every
    // channel clamps to 0 or 255 while the pixels right at the ramp keep the edges
    // antialiased. Alpha is left alone.
    private fun binaryColorFilter(threshold: Int): ColorMatrixColorFilter =
        binaryColorFilters.getOrPut(threshold) {
            val offset = -BINARY_CONTRAST * threshold
            ColorMatrixColorFilter(
                ColorMatrix().apply {
                    setSaturation(0.0f)
                    postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                BINARY_CONTRAST, 0.0f, 0.0f, 0.0f, offset,
                                0.0f, BINARY_CONTRAST, 0.0f, 0.0f, offset,
                                0.0f, 0.0f, BINARY_CONTRAST, 0.0f, offset,
                                0.0f, 0.0f, 0.0f, 1.0f, 0.0f,
                            )
                        )
                    )
                }
            )
        }

    private fun iconBorderDrawable(context: Context): Drawable? {
        if (!iconBorder) {
            return null
        }
        val borderResource = if (circleIcons) {
            R.drawable.bg_icon_circle_border
        } else {
            R.drawable.bg_icon_border
        }
        return AppCompatResources.getDrawable(context, borderResource)
    }

    // NOTE: Used when the icon is drawn without padding. An adaptive icon draws full bleed
    // and keeps its content inside the safe zone, so the shape can be cut at the view bounds
    // without losing anything. Icons that are not adaptive are wrapped in one, which shrinks
    // them onto a white background the same way the platform does for legacy icons.
    private fun adaptiveIcon(icon: Drawable): Drawable =
        if (icon is AdaptiveIconDrawable) {
            icon
        } else {
            AdaptiveIconDrawable(
                ColorDrawable(Color.WHITE),
                InsetDrawable(icon, LEGACY_ICON_INSET),
            )
        }

    // NOTE: The themed icon layer an app ships for Android 13. It is meant to be tinted by
    // the launcher, so it is painted black on a white background. Wrapping it in an adaptive
    // icon keeps the safe zone scaling, which is what makes it match the size of the other
    // icons. The background has to be opaque: an adaptive icon fills its layer bitmap with
    // black before drawing the layers, so a transparent background leaves a black blob.
    private fun monochromeIcon(icon: Drawable): Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return null
        }
        val monochrome = (icon as? AdaptiveIconDrawable)?.monochrome ?: return null
        return AdaptiveIconDrawable(
            ColorDrawable(Color.WHITE),
            monochrome.mutate().apply { setTint(Color.BLACK) },
        )
    }

    private fun applyIconAppearance(icon: ImageView, appInfo: AppInfo) {
        val themedIcon = if (monochromeIcons) monochromeIcon(appInfo.icon) else null
        val iconDrawable = themedIcon ?: appInfo.icon
        icon.setImageDrawable(
            if (circleIcons) {
                shapedIcons.getOrPut(appInfo.id) {
                    ShapedIconDrawable(adaptiveIcon(iconDrawable))
                }
            } else {
                iconDrawable
            }
        )
        icon.setBackgroundResource(
            if (circleIcons) R.drawable.bg_icon_circle else R.drawable.bg_icon
        )
        icon.foreground = iconBorderDrawable(icon.context)
        val padding = if (iconPadding) {
            (ICON_PADDING_DP * icon.resources.displayMetrics.density).roundToInt()
        } else {
            0
        }
        icon.setPadding(padding, padding, padding, padding)
        // An icon without a themed layer keeps its own drawing, so it is reduced to two tones.
        icon.colorFilter = if (monochromeIcons && themedIcon == null) {
            binaryColorFilter(iconThreshold(appInfo))
        } else {
            null
        }
    }

    private fun applyLabelColor(label: TextView) {
        val textColor = if (wallpaperSupportsDarkText) Color.BLACK else Color.WHITE
        val shadowColor = if (wallpaperSupportsDarkText) Color.WHITE else Color.BLACK
        label.setTextColor(textColor)
        label.setShadowLayer(1f, 0f, 1f, shadowColor)
    }

    class PageViewHolder(page: View, val cells: List<View>) : RecyclerView.ViewHolder(page)

    override fun getItemCount(): Int = pages.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val page = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pageHorizontalPadding, pageTopPadding, pageHorizontalPadding, 0)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        val cells = buildList {
            repeat(rows) {
                val row = LinearLayout(parent.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                page.addView(
                    row,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f)
                )
                repeat(columns) {
                    val cell = inflater.inflate(R.layout.li_app, row, false)
                    row.addView(
                        cell,
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f)
                    )
                    add(cell)
                }
            }
        }
        onPageCreated(page)
        return PageViewHolder(page, cells)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        val appInfoList = pages[position]
        holder.cells.forEachIndexed { index, cell ->
            val content = cell.findViewById<View>(R.id.content)
            val appInfo = appInfoList.getOrNull(index)
            if (appInfo == null) {
                content.visibility = View.INVISIBLE
                content.setOnClickListener(null)
                content.setOnLongClickListener(null)
            } else {
                content.visibility = View.VISIBLE
                applyIconAppearance(cell.findViewById(R.id.icon), appInfo)
                val label = cell.findViewById<TextView>(R.id.label)
                label.text = appInfo.label
                applyLabelColor(label)
                content.setOnClickListener {
                    onClick(appInfo)
                }
                content.setOnLongClickListener {
                    onLongClick(appInfo, content)
                    true
                }
            }
        }
    }
}

// NOTE: Cuts the icon at its own bounds instead of the view bounds, so the circle follows
// the icon even when padding draws it smaller than the view. Drawing goes through a bitmap
// shader because a clipped path is not antialiased.
private class ShapedIconDrawable(private val source: Drawable) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shapeBounds = RectF()
    private var shaped: Bitmap? = null

    override fun getIntrinsicWidth(): Int = source.intrinsicWidth

    override fun getIntrinsicHeight(): Int = source.intrinsicHeight

    override fun onBoundsChange(bounds: Rect) {
        shapeBounds.set(bounds)
        shaped = null
        paint.shader = null
    }

    override fun draw(canvas: Canvas) {
        val width = bounds.width()
        val height = bounds.height()
        if (width <= 0 || height <= 0) {
            return
        }
        if (shaped == null) {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            source.setBounds(0, 0, width, height)
            source.draw(Canvas(bitmap))
            shaped = bitmap
            paint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply {
                    setLocalMatrix(
                        Matrix().apply {
                            setTranslate(bounds.left.toFloat(), bounds.top.toFloat())
                        }
                    )
                }
        }
        val radius = minOf(width, height) / 2.0f
        canvas.drawRoundRect(shapeBounds, radius, radius, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Drawable", ReplaceWith("PixelFormat.TRANSLUCENT"))
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
