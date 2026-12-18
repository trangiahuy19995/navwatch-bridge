package com.navwatch.bridge.relay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.navwatch.bridge.model.ManeuverDirection

object TurnArrowBitmapFactory {

    fun create(direction: ManeuverDirection, isUrgent: Boolean = false): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // High-contrast dark background circle
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isUrgent) Color.parseColor("#7C2D12") else Color.parseColor("#0F172A")
            style = Paint.Style.FILL
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 2f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                isUrgent -> Color.parseColor("#FACC15")
                direction == ManeuverDirection.ARRIVE -> Color.parseColor("#4ADE80")
                else -> Color.parseColor("#38BDF8")
            }
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5f, borderPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                isUrgent -> Color.parseColor("#FACC15")
                direction == ManeuverDirection.ARRIVE -> Color.parseColor("#4ADE80")
                else -> Color.WHITE
            }
            style = Paint.Style.STROKE
            strokeWidth = 12f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        when (direction) {
            ManeuverDirection.TURN_RIGHT -> drawTurn(canvas, strokePaint, right = true, angle = 0f)
            ManeuverDirection.TURN_LEFT -> drawTurn(canvas, strokePaint, right = false, angle = 0f)
            ManeuverDirection.SLIGHT_RIGHT -> drawSlight(canvas, strokePaint, right = true)
            ManeuverDirection.SLIGHT_LEFT -> drawSlight(canvas, strokePaint, right = false)
            ManeuverDirection.SHARP_RIGHT -> drawSharp(canvas, strokePaint, right = true)
            ManeuverDirection.SHARP_LEFT -> drawSharp(canvas, strokePaint, right = false)
            ManeuverDirection.U_TURN -> drawUTurn(canvas, strokePaint)
            ManeuverDirection.ROUNDABOUT -> drawRoundabout(canvas, strokePaint)
            ManeuverDirection.MERGE_EXIT -> drawSlight(canvas, strokePaint, right = true)
            ManeuverDirection.ARRIVE -> drawArriveFlag(canvas, strokePaint)
            ManeuverDirection.STRAIGHT, ManeuverDirection.UNKNOWN -> drawStraight(canvas, strokePaint)
        }

        return bitmap
    }

    private fun drawStraight(canvas: Canvas, paint: Paint) {
        val path = Path().apply {
            moveTo(64f, 96f)
            lineTo(64f, 32f)
            moveTo(42f, 52f)
            lineTo(64f, 30f)
            lineTo(86f, 52f)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawTurn(canvas: Canvas, paint: Paint, right: Boolean, angle: Float) {
        val dir = if (right) 1f else -1f
        val path = Path().apply {
            moveTo(64f - 18f * dir, 96f)
            lineTo(64f - 18f * dir, 56f)
            quadTo(64f - 18f * dir, 44f, 64f, 44f)
            lineTo(64f + 26f * dir, 44f)
            moveTo(64f + 10f * dir, 28f)
            lineTo(64f + 28f * dir, 44f)
            lineTo(64f + 10f * dir, 60f)
        }
        if (angle != 0f) {
            canvas.save()
            canvas.rotate(angle, 64f, 64f)
            canvas.drawPath(path, paint)
            canvas.restore()
        } else {
            canvas.drawPath(path, paint)
        }
    }

    private fun drawSlight(canvas: Canvas, paint: Paint, right: Boolean) {
        val dir = if (right) 1f else -1f
        val path = Path().apply {
            moveTo(64f - 12f * dir, 96f)
            lineTo(64f - 12f * dir, 64f)
            lineTo(64f + 20f * dir, 34f)
            moveTo(64f + 2f * dir, 34f)
            lineTo(64f + 22f * dir, 32f)
            lineTo(64f + 20f * dir, 52f)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawSharp(canvas: Canvas, paint: Paint, right: Boolean) {
        val dir = if (right) 1f else -1f
        val path = Path().apply {
            moveTo(64f - 20f * dir, 96f)
            lineTo(64f - 20f * dir, 42f)
            lineTo(64f + 22f * dir, 72f)
            moveTo(64f + 18f * dir, 52f)
            lineTo(64f + 24f * dir, 74f)
            lineTo(64f + 2f * dir, 78f)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawUTurn(canvas: Canvas, paint: Paint) {
        val path = Path().apply {
            moveTo(44f, 94f)
            lineTo(44f, 48f)
            arcTo(RectF(44f, 28f, 84f, 68f), 180f, 180f, false)
            lineTo(84f, 80f)
            moveTo(68f, 66f)
            lineTo(84f, 82f)
            lineTo(98f, 66f)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawRoundabout(canvas: Canvas, paint: Paint) {
        canvas.drawCircle(64f, 64f, 18f, paint)
        val path = Path().apply {
            moveTo(64f, 98f)
            lineTo(64f, 82f)
            moveTo(78f, 52f)
            lineTo(94f, 36f)
            moveTo(78f, 36f)
            lineTo(94f, 36f)
            lineTo(94f, 52f)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawArriveFlag(canvas: Canvas, paint: Paint) {
        val path = Path().apply {
            moveTo(46f, 96f)
            lineTo(46f, 34f)
            lineTo(86f, 48f)
            lineTo(46f, 62f)
        }
        canvas.drawPath(path, paint)
    }
}
