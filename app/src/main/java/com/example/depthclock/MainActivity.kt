package com.example.depthclock

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.*
import java.io.File

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("p", 0) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }

        fun button(t: String, f: () -> Unit) = Button(this).apply {
            text = t; setOnClickListener { f() }; root.addView(this)
        }
        fun bar(label: String, key: String, def: Int, max: Int) {
            root.addView(TextView(this).apply { text = label; setPadding(0, 32, 0, 0) })
            root.addView(SeekBar(this).apply {
                this.max = max; progress = prefs.getInt(key, def)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {}
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) { prefs.edit().putInt(key, progress).apply() }
                })
            })
        }

        root.addView(TextView(this).apply { text = "Depth Clock"; textSize = 28f })
        button("1. Choose background image") { pick(1) }
        button("2. Choose subject cutout (PNG)") { pick(2) }
        bar("Clock width %", "w", 82, 110)
        bar("Clock left-right %", "x", 50, 100)
        bar("Clock distance from top %", "y", 10, 80)
        bar("Clock opacity %", "a", 55, 100)
        button("Change clock colour") {
            prefs.edit().putInt("col", (prefs.getInt("col", 0) + 1) % CLOCK_COLORS.size).apply()
        }
        root.addView(Switch(this).apply {
            text = "Show clock on home screen"
            setPadding(0, 32, 0, 32)
            isChecked = prefs.getBoolean("home", false)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("home", on).apply() }
        })
        button("Set as wallpaper") {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this, DepthWallpaperService::class.java)))
        }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun pick(code: Int) = startActivityForResult(
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), code)

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        contentResolver.openInputStream(uri)?.use { i ->
            File(filesDir, if (rc == 1) "bg.png" else "cut.png").outputStream().use { i.copyTo(it) }
        }
        prefs.edit().putLong("rev", System.currentTimeMillis()).apply()
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
    }
}
