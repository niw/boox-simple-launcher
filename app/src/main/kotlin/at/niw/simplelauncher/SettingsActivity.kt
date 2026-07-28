package at.niw.simplelauncher

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.appcompat.widget.Toolbar

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val settingsRepository = SettingsRepository(this)

        findViewById<Toolbar>(R.id.toolbar).setNavigationOnClickListener {
            finish()
        }
        findViewById<View>(R.id.homeScreenApps).setOnClickListener {
            startActivity(Intent(this, AddAppsActivity::class.java))
        }

        val monochromeIconsToggle = findViewById<SwitchCompat>(R.id.monochromeIconsToggle)
        monochromeIconsToggle.isChecked = settingsRepository.monochromeIcons
        monochromeIconsToggle.setOnCheckedChangeListener { _, isChecked ->
            settingsRepository.monochromeIcons = isChecked
        }
        findViewById<View>(R.id.monochromeIcons).setOnClickListener {
            monochromeIconsToggle.toggle()
        }

        val circleIconsToggle = findViewById<SwitchCompat>(R.id.circleIconsToggle)
        circleIconsToggle.isChecked = settingsRepository.circleIcons
        circleIconsToggle.setOnCheckedChangeListener { _, isChecked ->
            settingsRepository.circleIcons = isChecked
        }
        findViewById<View>(R.id.circleIcons).setOnClickListener {
            circleIconsToggle.toggle()
        }

        val iconPaddingToggle = findViewById<SwitchCompat>(R.id.iconPaddingToggle)
        iconPaddingToggle.isChecked = settingsRepository.iconPadding
        iconPaddingToggle.setOnCheckedChangeListener { _, isChecked ->
            settingsRepository.iconPadding = isChecked
        }
        findViewById<View>(R.id.iconPadding).setOnClickListener {
            iconPaddingToggle.toggle()
        }

        val iconBorderToggle = findViewById<SwitchCompat>(R.id.iconBorderToggle)
        iconBorderToggle.isChecked = settingsRepository.iconBorder
        iconBorderToggle.setOnCheckedChangeListener { _, isChecked ->
            settingsRepository.iconBorder = isChecked
        }
        findViewById<View>(R.id.iconBorder).setOnClickListener {
            iconBorderToggle.toggle()
        }
    }
}
