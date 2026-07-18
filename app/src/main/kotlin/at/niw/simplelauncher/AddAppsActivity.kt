package at.niw.simplelauncher

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.SwitchCompat
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class AddAppsActivity : AppCompatActivity() {
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var adapter: AppToggleAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_apps)

        settingsRepository = SettingsRepository(this)

        findViewById<Toolbar>(R.id.toolbar).setNavigationOnClickListener {
            finish()
        }

        adapter = AppToggleAdapter { appInfo, onHomeScreen ->
            settingsRepository.setAppHidden(appInfo.id, !onHomeScreen)
        }
        val appList = findViewById<RecyclerView>(R.id.appList)
        appList.adapter = adapter
        appList.layoutManager = LinearLayoutManager(this)
        val itemDecoration = DividerItemDecoration(this, DividerItemDecoration.VERTICAL)
        AppCompatResources.getDrawable(this, R.drawable.divider)?.let { divider ->
            itemDecoration.setDrawable(divider)
        }
        appList.addItemDecoration(itemDecoration)
    }

    override fun onResume() {
        super.onResume()
        refreshApps()
    }

    private fun refreshApps() {
        val appInfoList = AppInfoList.create(this)
        val installedAppIds = appInfoList.map { it.id }.toSet()
        settingsRepository.pruneHiddenAppIds(installedAppIds)
        adapter.update(appInfoList, installedAppIds - settingsRepository.hiddenAppIds)
    }
}

private class AppToggleAdapter(
    private val onToggle: (AppInfo, Boolean) -> Unit,
) : RecyclerView.Adapter<AppToggleAdapter.ViewHolder>() {
    private var appInfoList = emptyList<AppInfo>()
    private var homeScreenAppIds = emptySet<String>()

    fun update(newAppInfoList: List<AppInfo>, newHomeScreenAppIds: Set<String>) {
        appInfoList = newAppInfoList
        homeScreenAppIds = newHomeScreenAppIds
        notifyDataSetChanged()
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.icon)
        val label: TextView = view.findViewById(R.id.label)
        val toggle: SwitchCompat = view.findViewById(R.id.toggle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.li_add_app, parent, false)
        return ViewHolder(view)
    }

    override fun getItemCount(): Int = appInfoList.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val appInfo = appInfoList[position]
        holder.icon.setImageDrawable(appInfo.icon)
        holder.label.text = appInfo.label
        holder.toggle.setOnCheckedChangeListener(null)
        holder.toggle.isChecked = appInfo.id in homeScreenAppIds
        holder.toggle.setOnCheckedChangeListener { _, isChecked ->
            homeScreenAppIds = if (isChecked) {
                homeScreenAppIds + appInfo.id
            } else {
                homeScreenAppIds - appInfo.id
            }
            onToggle(appInfo, isChecked)
        }
        holder.itemView.setOnClickListener {
            holder.toggle.toggle()
        }
    }
}
