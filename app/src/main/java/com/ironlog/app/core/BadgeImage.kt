package com.ironlog.app.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.ironlog.app.domain.Badge
import com.ironlog.app.domain.BadgeKind
import java.io.File
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

/** Renders a badge as a 1080x1920 Instagram-story image and hands it to the share sheet. */
object BadgeImage {

    const val WIDTH = 1080
    const val HEIGHT = 1920

    private val EMBER = Color.parseColor("#FF6A3D")
    private val EMBER_LIGHT = Color.parseColor("#FFB38A")
    private val MINT = Color.parseColor("#35D0BA")
    private val VIOLET = Color.parseColor("#7C6CFF")

    private fun accentFor(kind: BadgeKind) = when (kind) {
        BadgeKind.STREAK -> EMBER
        BadgeKind.WORKOUTS -> VIOLET
        BadgeKind.FIRST_PR -> MINT
    }

    fun render(badge: Badge, date: LocalDate = LocalDate.now()): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val accent = accentFor(badge.kind)
        val cx = WIDTH / 2f

        // Background: near-black fading into a warm tint at the bottom.
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, HEIGHT.toFloat(),
                intArrayOf(Color.parseColor("#0B0C10"), Color.parseColor("#14161C"), tint(accent, 0.30f)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bg)

        // Glow behind the emblem.
        val emblemY = 640f
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, emblemY, 520f,
                intArrayOf(withAlpha(accent, 90), withAlpha(accent, 0)),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(cx, emblemY, 520f, glow)

        drawEmblem(c, badge.kind, cx, emblemY, accent)

        val white = Color.parseColor("#ECEDF1")
        val grey = Color.parseColor("#9AA1AF")

        // Big number.
        val number = when (badge.kind) {
            BadgeKind.FIRST_PR -> "PR"
            else -> badge.threshold.toString()
        }
        text(c, number, cx, 1210f, if (number.length > 3) 280f else 360f, white, bold = true)
        text(c, badge.unit, cx, 1300f, 56f, accent, bold = true, spacing = 0.18f)
        text(c, badge.title, cx, 1420f, 72f, white, bold = false)
        text(c, date.longLabel(), cx, 1500f, 46f, grey, bold = false)

        // Wordmark.
        text(c, "IRONLOG", cx, 1760f, 64f, white, bold = true, spacing = 0.35f)
        text(c, "Train. Log. Repeat.", cx, 1820f, 36f, grey, bold = false)
        return bmp
    }

    private fun drawEmblem(c: Canvas, kind: BadgeKind, cx: Float, cy: Float, accent: Int) {
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 18f
            color = accent
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = withAlpha(accent, 40)
        }
        c.drawCircle(cx, cy, 330f, fill)
        c.drawCircle(cx, cy, 330f, ring)
        ring.strokeWidth = 5f
        ring.color = withAlpha(accent, 120)
        c.drawCircle(cx, cy, 366f, ring)

        when (kind) {
            BadgeKind.STREAK -> drawFlame(c, cx, cy, accent)
            BadgeKind.WORKOUTS -> drawDumbbell(c, cx, cy, accent)
            BadgeKind.FIRST_PR -> drawStar(c, cx, cy, accent)
        }
    }

    private fun drawFlame(c: Canvas, cx: Float, cy: Float, accent: Int) {
        val outer = Path().apply {
            moveTo(cx, cy - 230f)
            cubicTo(cx + 40f, cy - 120f, cx + 190f, cy - 60f, cx + 170f, cy + 90f)
            cubicTo(cx + 155f, cy + 200f, cx + 70f, cy + 245f, cx, cy + 245f)
            cubicTo(cx - 70f, cy + 245f, cx - 155f, cy + 200f, cx - 170f, cy + 90f)
            cubicTo(cx - 180f, cy - 10f, cx - 90f, cy - 60f, cx - 60f, cy - 140f)
            cubicTo(cx - 30f, cy - 110f, cx - 20f, cy - 150f, cx, cy - 230f)
            close()
        }
        c.drawPath(outer, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(cx, cy - 230f, cx, cy + 245f, EMBER_LIGHT, accent, Shader.TileMode.CLAMP)
        })
        val inner = Path().apply {
            moveTo(cx, cy + 20f)
            cubicTo(cx + 25f, cy + 70f, cx + 90f, cy + 100f, cx + 75f, cy + 170f)
            cubicTo(cx + 62f, cy + 215f, cx + 30f, cy + 232f, cx, cy + 232f)
            cubicTo(cx - 30f, cy + 232f, cx - 62f, cy + 215f, cx - 75f, cy + 170f)
            cubicTo(cx - 88f, cy + 105f, cx - 20f, cy + 70f, cx, cy + 20f)
            close()
        }
        c.drawPath(inner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFE3D2") })
    }

    private fun drawDumbbell(c: Canvas, cx: Float, cy: Float, accent: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val r = 28f
        c.drawRoundRect(cx - 150f, cy - 18f, cx + 150f, cy + 18f, 14f, 14f, p)
        for (side in listOf(-1f, 1f)) {
            c.drawRoundRect(
                minOf(cx + side * 120f, cx + side * 170f), cy - 110f,
                maxOf(cx + side * 120f, cx + side * 170f), cy + 110f, r, r, p
            )
            c.drawRoundRect(
                minOf(cx + side * 178f, cx + side * 215f), cy - 70f,
                maxOf(cx + side * 178f, cx + side * 215f), cy + 70f, r, r, p
            )
        }
    }

    private fun drawStar(c: Canvas, cx: Float, cy: Float, accent: Int) {
        val path = Path()
        val outerR = 230f
        val innerR = 100f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val a = Math.toRadians(-90.0 + i * 36.0)
            val x = cx + (r * cos(a)).toFloat()
            val y = cy + 10f + (r * sin(a)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
    }

    private fun text(
        c: Canvas, s: String, x: Float, baseline: Float, size: Float, color: Int,
        bold: Boolean, spacing: Float = 0f
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            textAlign = Paint.Align.CENTER
            letterSpacing = spacing
            typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        }
        c.drawText(s, x, baseline, paint)
    }

    private fun withAlpha(color: Int, alpha: Int) =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    private fun tint(color: Int, amount: Float): Int {
        val base = Color.parseColor("#0B0C10")
        fun mix(a: Int, b: Int) = (a + (b - a) * amount).toInt()
        return Color.rgb(
            mix(Color.red(base), Color.red(color)),
            mix(Color.green(base), Color.green(color)),
            mix(Color.blue(base), Color.blue(color))
        )
    }

    /** Writes [bitmap] into the app cache and returns the file. */
    fun save(context: Context, bitmap: Bitmap, badge: Badge): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "ironlog-${badge.id}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** Renders, saves and opens the share sheet (Instagram shows up as a target when installed). */
    fun share(context: Context, badge: Badge) {
        val file = save(context, render(badge), badge)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "${badge.title} \u2013 IronLog")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Share badge").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
