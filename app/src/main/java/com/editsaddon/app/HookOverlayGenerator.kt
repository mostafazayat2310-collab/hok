package com.editsaddon.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream

object HookOverlayGenerator {

    fun saveHookBannerPng(
        outputFile: File,
        text: String,
        styleIndex: Int,
        width: Int = 1080,
        height: Int = 1920
    ) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val boxLeft = 65f
        val boxRight = width - 65f
        val boxTop = 190f
        val boxBottom = 430f
        val rect = RectF(boxLeft, boxTop, boxRight, boxBottom)

        when (styleIndex) {
            0 -> {
                bgPaint.color = Color.parseColor("#E6D90429")
                borderPaint.color = Color.WHITE
                textPaint.color = Color.WHITE
            }
            1 -> {
                bgPaint.color = Color.parseColor("#F5FFD60A")
                borderPaint.color = Color.BLACK
                textPaint.color = Color.BLACK
            }
            2 -> {
                bgPaint.color = Color.parseColor("#E6121212")
                borderPaint.color = Color.parseColor("#00E5FF")
                textPaint.color = Color.WHITE
            }
            3 -> {
                bgPaint.color = Color.parseColor("#EB0B3D2E")
                borderPaint.color = Color.parseColor("#38B000")
                textPaint.color = Color.WHITE
            }
            4 -> {
                val flashGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        width / 2f,
                        (boxTop + boxBottom) / 2f,
                        540f,
                        intArrayOf(
                            Color.parseColor("#6600E5FF"),
                            Color.parseColor("#337B2CBF"),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), 650f, flashGlow)

                bgPaint.shader = LinearGradient(
                    boxLeft, boxTop, boxRight, boxBottom,
                    Color.parseColor("#F010002B"),
                    Color.parseColor("#F0240046"),
                    Shader.TileMode.CLAMP
                )
                borderPaint.color = Color.parseColor("#00F5D4")
                textPaint.color = Color.parseColor("#FFF75E")
                textPaint.setShadowLayer(14f, 0f, 0f, Color.parseColor("#00E5FF"))
            }
            else -> {
                val strobeGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        width / 2f,
                        (boxTop + boxBottom) / 2f,
                        620f,
                        intArrayOf(
                            Color.parseColor("#CCFFFFFF"),
                            Color.parseColor("#55FFF3B0"),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), 720f, strobeGlow)

                bgPaint.color = Color.parseColor("#FAFFFFFF")
                borderPaint.color = Color.parseColor("#FF0055")
                textPaint.color = Color.parseColor("#111111")
            }
        }

        canvas.drawRoundRect(rect, 34f, 34f, bgPaint)
        canvas.drawRoundRect(rect, 34f, 34f, borderPaint)

        if (styleIndex == 4) {
            drawLightningBolt(canvas, boxRight - 85f, boxTop + 36f)
            drawLightningBolt(canvas, boxLeft + 55f, boxTop + 36f)
        }

        if (styleIndex == 5) {
            drawFlashStar(canvas, boxRight - 72f, boxTop + 70f)
            drawFlashStar(canvas, boxLeft + 72f, boxTop + 70f)
        }

        val innerWidth = ((boxRight - boxLeft) - 200f).toInt().coerceAtLeast(300)
        val staticLayout = StaticLayout.Builder
            .obtain(text, 0, text.length, textPaint, innerWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.0f)
            .setIncludePad(false)
            .build()

        canvas.save()
        val textX = boxLeft + ((boxRight - boxLeft) - innerWidth) / 2f
        val textY = boxTop + ((boxBottom - boxTop) - staticLayout.height) / 2f
        canvas.translate(textX, textY)
        staticLayout.draw(canvas)
        canvas.restore()

        FileOutputStream(outputFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
    }

    private fun drawLightningBolt(canvas: Canvas, startX: Float, startY: Float) {
        val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD60A")
            style = Paint.Style.FILL
        }
        val path = Path().apply {
            moveTo(startX + 18f, startY)
            lineTo(startX, startY + 48f)
            lineTo(startX + 16f, startY + 48f)
            lineTo(startX + 6f, startY + 95f)
            lineTo(startX + 38f, startY + 38f)
            lineTo(startX + 20f, startY + 38f)
            close()
        }
        canvas.drawPath(path, boltPaint)
    }

    private fun drawFlashStar(canvas: Canvas, cx: Float, cy: Float) {
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF9E00")
            style = Paint.Style.FILL
        }
        val path = Path().apply {
            moveTo(cx, cy - 34f)
            lineTo(cx + 9f, cy - 9f)
            lineTo(cx + 34f, cy)
            lineTo(cx + 9f, cy + 9f)
            lineTo(cx, cy + 34f)
            lineTo(cx - 9f, cy + 9f)
            lineTo(cx - 34f, cy)
            lineTo(cx - 9f, cy - 9f)
            close()
        }
        canvas.drawPath(path, starPaint)
    }
}
