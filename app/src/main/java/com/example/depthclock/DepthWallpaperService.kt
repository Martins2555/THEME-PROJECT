package com.example.depthclock

import android.app.KeyguardManager
import android.content.*
import android.graphics.*
import android.service.wallpaper.WallpaperService
import android.text.format.DateFormat
import android.view.SurfaceHolder
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

val CLOCK_COLORS = intArrayOf(0xC8C8C8, 0xFFFFFF, 0xFF4D4D, 0x7FD6FF)

class DepthWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = E()

    inner class E : Engine() {
        private val prefs = getSharedPreferences("p", 0)
        private var bg: Bitmap? = null
        private var cut: Bitmap? = null
        private var visible = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val clock = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textScaleX = 0.7f
        }
        private val tick = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { draw() }
        }
        private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> load(); draw() }

        override fun onCreate(h: SurfaceHolder) {
            super.onCreate(h)
            load()
            prefs.registerOnSharedPreferenceChangeListener(listener)
            registerReceiver(tick, IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            })
        }

        override fun onDestroy() {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            unregisterReceiver(tick)
            super.onDestroy()
        }

        override fun onVisibilityChanged(v: Boolean) { visible = v; if (v) draw() }
        override fun onSurfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) { super.onSurfaceChanged(h, f, w, hh); draw() }

        private fun load() {
            bg = File(filesDir, "bg.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            cut = File(filesDir, "cut.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
        }

        private fun draw() {
            if (!visible) return
            val holder = surfaceHolder
            val c = holder.lockCanvas() ?: return
            try {
                c.drawColor(Color.BLACK)
                bg?.let { cover(c, it) }
                if (showClock()) drawClock(c)
                cut?.let { cover(c, it) }
            } finally {
                holder.unlockCanvasAndPost(c)
            }
        }

        // Clock only while the phone is locked (so it never shows on the home screen),
        // unless "Show clock on home screen" is switched on in the app.
        private fun showClock(): Boolean {
            if (isPreview || prefs.getBoolean("home", false)) return true
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            return km.isKeyguardLocked
        }

        private fun cover(c: Canvas, b: Bitmap) {
            val s = maxOf(c.width / b.width.toFloat(), c.height / b.height.toFloat())
            c.save()
            c.translate((c.width - b.width * s) / 2f, (c.height - b.height * s) / 2f)
            c.scale(s, s)
            c.drawBitmap(b, 0f, 0f, paint)
            c.restore()
        }

        private fun drawClock(c: Canvas) {
            val fmt = if (DateFormat.is24HourFormat(this@DepthWallpaperService)) "H:mm" else "h:mm"
            val text = SimpleDateFormat(fmt, Locale.getDefault()).format(Date())
            val widthPct = prefs.getInt("w", 82)
            val topPct = prefs.getInt("y", 10)
            val xPct = prefs.getInt("x", 50)
            val a = prefs.getInt("a", 55) / 100f
            val rgb = CLOCK_COLORS[prefs.getInt("col", 0) % CLOCK_COLORS.size]
            clock.textSize = 100f
            clock.color = Color.WHITE
            val w100 = clock.measureText(text)
            val size = minOf(100f * c.width * widthPct / 100f / w100, c.height * 0.5f)
            clock.textSize = size
            val tw = clock.measureText(text)
            val pad = (size * 0.15f).toInt()
            val lw = (tw + pad * 2).toInt() + 2
            val lh = (size * 1.3f + pad * 2).toInt()
            val baseline = pad - clock.fontMetrics.ascent
            val cfg = Bitmap.Config.ARGB_8888

            // digit shape
            val mk = Bitmap.createBitmap(lw, lh, cfg)
            Canvas(mk).drawText(text, lw / 2f, baseline, clock)

            // translucent glass fill: tinted gradient plus a bright sheen on the top
            val fill = Bitmap.createBitmap(lw, lh, cfg)
            val fc = Canvas(fill)
            fun al(x: Float) = ((rgb or 0xFF000000.toInt()) and 0x00FFFFFF) or ((x.coerceIn(0f, 1f) * 255).toInt() shl 24)
            fc.drawRect(0f, 0f, lw.toFloat(), lh.toFloat(), Paint().apply {
                shader = LinearGradient(0f, pad.toFloat(), 0f, pad + size,
                    intArrayOf(al(a * .95f), al(a * .7f), al(a * .85f)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            })
            fc.drawRect(0f, pad.toFloat(), lw.toFloat(), pad + size * .45f, Paint().apply {
                shader = LinearGradient(0f, pad.toFloat(), 0f, pad + size * .45f,
                    Color.argb(72, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
            })
            fc.drawBitmap(mk, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })

            val out = Bitmap.createBitmap(lw, lh, cfg)
            val oc = Canvas(out)

            // soft drop shadow
            val off = IntArray(2)
            val sh = mk.extractAlpha(Paint().apply {
                maskFilter = BlurMaskFilter(size * .06f, BlurMaskFilter.Blur.NORMAL)
            }, off)
            oc.drawBitmap(sh, off[0].toFloat(), off[1] + size * .02f,
                Paint().apply { color = Color.argb((a * 130).toInt(), 0, 0, 0) })
            sh.recycle()
            oc.drawBitmap(fill, 0f, 0f, null)

            // bevel: light rim on the top-left edges, dark rim on the bottom-right edges
            fun rim(dx: Float, dy: Float, col: Int) {
                val r = Bitmap.createBitmap(lw, lh, cfg)
                val rc = Canvas(r)
                rc.drawBitmap(mk, 0f, 0f, null)
                rc.drawBitmap(mk, dx, dy, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
                rc.drawColor(col, PorterDuff.Mode.SRC_IN)
                oc.drawBitmap(r, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                r.recycle()
            }
            val d = maxOf(2f, size * .011f)
            rim(d, d, Color.argb(217, 255, 255, 255))
            rim(-d, -d, Color.argb(140, 0, 0, 0))

            c.drawBitmap(out, c.width * xPct / 100f - lw / 2f, c.height * topPct / 100f - pad, null)
            mk.recycle(); fill.recycle(); out.recycle()
        }
    }
}
