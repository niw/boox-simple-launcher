package at.niw.simplelauncher

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<Toolbar>(R.id.toolbar).setNavigationOnClickListener {
            finish()
        }
        findViewById<View>(R.id.homeScreenApps).setOnClickListener {
            startActivity(Intent(this, AddAppsActivity::class.java))
        }
    }
}
