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

            // Royal radial gradient background
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            bgPaint.shader = RadialGradient(
                w / 2f, h * 0.35f, w * 0.85f,
                intArrayOf(Color.parseColor("#1D4ED8"), Color.parseColor("#0B1C45"), Color.parseColor("#040B1E")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            // Gold Royal Frame Border
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 16f
                color = Color.parseColor("#F7C631")
            }
            canvas.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 48f, 48f, framePaint)

            // Top Ribbon Banner
            val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B91C1C")
            }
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
            centerText.textSize = 46f
            canvas.drawText("👑 LUDO CROWN CHAMPION 👑", w / 2f, 154f, centerText)

            // Trophy Emoji & Winner Name
            centerText.textSize = 140f
            canvas.drawText("🏆", w / 2f, 345f, centerText)

            centerText.color = Color.WHITE
            centerText.textSize = 72f
            canvas.drawText(playerName.uppercase(), w / 2f, 455f, centerText)

            // Reward Pill Box
            val prizeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#065F46") }
            canvas.drawRoundRect(RectF(120f, 505f, w - 120f, 655f), 36f, 36f, prizeBg)
            canvas.drawRoundRect(RectF(120f, 505f, w - 120f, 655f), 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = Color.parseColor("#4ADE80")
            })
            centerText.color = Color.parseColor("#FDE047")
            centerText.textSize = 62f
            canvas.drawText("WON $rewardLabel!", w / 2f, 602f, centerText)

            // Stats Strip
            centerText.color = Color.parseColor("#BFDBFE")
            centerText.textSize = 36f
            canvas.drawText("$modeLabel  •  ⚔ $captures Captures  •  ⭐ $score Pts", w / 2f, 745f, centerText)

            // Referral Footer Card
            val footBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#13295C") }
            canvas.drawRoundRect(RectF(110f, 805f, w - 110f, 975f), 28f, 28f, footBg)
            centerText.color = Color.parseColor("#F7C631")
            centerText.textSize = 40f
            canvas.drawText("JOIN & USE CODE: ${referralCode.ifBlank { "CROWN2026" }}", w / 2f, 875f, centerText)
            centerText.color = Color.WHITE
            centerText.textSize = 30f
            canvas.drawText("ludo-crown-admin.vercel.app • Real Players, Instant Cash!", w / 2f, 935f, centerText)

            val dir = File(context.cacheDir, "posters").apply { mkdirs() }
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
            context.startActivity(Intent.createChooser(shareIntent, "Share Victory Poster"))
        } catch (_: Exception) {
            // Fallback plain text share
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "🏆 I just won $rewardLabel on Ludo Crown! Code: $referralCode")
            }
            context.startActivity(Intent.createChooser(fallback, "Share Victory"))
        }
    }
}
