package at.niw.simplelauncher

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppPageAdapter(
    private val columns: Int,
    private val rows: Int,
    private val onClick: (AppInfo) -> Unit,
    private val onLongClick: (AppInfo, View) -> Unit,
    private val onPageCreated: (View) -> Unit,
) : RecyclerView.Adapter<AppPageAdapter.PageViewHolder>() {

    private var pages = emptyList<List<AppInfo>>()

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
        notifyDataSetChanged()
    }

    fun setWallpaperSupportsDarkText(value: Boolean) {
        if (wallpaperSupportsDarkText != value) {
            wallpaperSupportsDarkText = value
            notifyDataSetChanged()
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
                cell.findViewById<ImageView>(R.id.icon).setImageDrawable(appInfo.icon)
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
