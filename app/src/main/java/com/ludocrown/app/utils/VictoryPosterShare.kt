package com.ludocrown.app.utils

import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a crisp 1080x1080 Branded Royal Victory Poster PNG & launches WhatsApp/Instagram Share Sheet!
 */
object VictoryPosterShare {
    private fun drawFittedCenteredText(
        canvas: Canvas,
        text: String,
        cx: Float,
        y: Float,
        paint: Paint,
        maxSize: Float,
        maxWidth: Float
    ) {
        var size = maxSize
        paint.textSize = size
        while (paint.measureText(text) > maxWidth && size > 24f) {
            size -= 3f
            paint.textSize = size
        }
        canvas.drawText(text, cx, y, paint)
    }

    fun shareVictoryPoster(
        context: Context,
        playerName: String,
        rewardLabel: String,
        modeLabel: String,
        captures: Int,
        score: Int,
        referralCode: String
    ) {
        try {
            val w = 1080
            val h = 1080
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            bgPaint.shader = RadialGradient(
                w / 2f, h * 0.35f, w * 0.85f,
                intArrayOf(Color.parseColor("#1D4ED8"), Color.parseColor("#0B1C45"), Color.parseColor("#040B1E")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 16f
                color = Color.parseColor("#F7C631")
            }
            canvas.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 48f, 48f, framePaint)

            val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B91C1C") }
            canvas.drawRoundRect(RectF(180f, 90f, w - 180f, 185f), 40f, 40f, ribbonPaint)
            canvas.drawRoundRect(RectF(180f, 90f, w - 180f, 185f), 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = Color.parseColor("#FDE047")
            })

            val centerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            centerText.color = Color.parseColor("#FDE047")
            drawFittedCenteredText(canvas, "👑 LUDO CROWN CHAMPION 👑", w / 2f, 154f, centerText, 46f, 680f)

            centerText.textSize = 140f
            canvas.drawText("🏆", w / 2f, 345f, centerText)

            centerText.color = Color.WHITE
            drawFittedCenteredText(canvas, playerName.uppercase(), w / 2f, 455f, centerText, 72f, 900f)

            val prizeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#065F46") }
            canvas.drawRoundRect(RectF(120f, 505f, w - 120f, 655f), 36f, 36f, prizeBg)
            canvas.drawRoundRect(RectF(120f, 505f, w - 120f, 655f), 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = Color.parseColor("#4ADE80")
            })
            centerText.color = Color.parseColor("#FDE047")
            drawFittedCenteredText(canvas, "WON $rewardLabel!", w / 2f, 602f, centerText, 62f, 800f)

            centerText.color = Color.parseColor("#BFDBFE")
            drawFittedCenteredText(canvas, "$modeLabel  •  ⚔ $captures Captures  •  ⭐ $score Pts", w / 2f, 745f, centerText, 36f, 920f)

            val footBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#13295C") }
            canvas.drawRoundRect(RectF(110f, 805f, w - 110f, 975f), 28f, 28f, footBg)
            centerText.color = Color.parseColor("#F7C631")
            drawFittedCenteredText(canvas, "JOIN & USE CODE: ${referralCode.ifBlank { "CROWN2026" }}", w / 2f, 875f, centerText, 40f, 820f)
            centerText.color = Color.WHITE
            drawFittedCenteredText(canvas, "ludo-crown-admin.vercel.app • Real Players, Instant Cash!", w / 2f, 935f, centerText, 30f, 820f)

            val dir = File(context.cacheDir, "posters").apply { mkdirs() }
            // Prune older poster PNGs so cache never grows unbounded
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach {
                try { it.delete() } catch (_: Exception) {}
            }
            val file = File(dir, "victory_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 95, out) }
            bmp.recycle()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "🏆 I just won $rewardLabel on Ludo Crown! 🎲👑\nUse my Referral Code: ${referralCode.ifBlank { "CROWN2026" }} for instant Bonus Cash!"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Victory Poster").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "🏆 I just won $rewardLabel on Ludo Crown! Code: ${referralCode.ifBlank { "CROWN2026" }}")
                }
                val chooser = Intent.createChooser(fallback, "Share Victory").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } catch (_: Exception) {
            }
        }
    }
}
