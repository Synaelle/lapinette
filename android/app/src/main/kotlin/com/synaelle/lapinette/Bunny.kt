// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.synaelle.lapinette.lib.Look
import com.synaelle.lapinette.lib.Pose

// the bunny is drawn on a grid of 52 by 47, cut where it goes behind what it peeks over
private const val GRID_WIDTH = 52f
private const val GRID_HEIGHT = 47f

/** With only the ears showing. */
private const val GRID_EARS = 27f

private fun path(vararg points: Float) = Path().apply {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
}

/**
 * The bunny that peeks over whatever is under it. Awake it keeps one ear up to listen. With
 * nothing to remember it sleeps, hides until only its ears show, or leans in from the side.
 * Both ears are one stroke of the same length and thickness.
 */
private class BunnyPainter(color: Int, ground: Int) {
    private val earUp = path(24f, 32f, 20.4f, 10.3f)
    private val earFolded = path(39f, 32f, 42f, 19.5f, 50f, 24f)
    private val earFoldedLeft = path(24f, 32f, 21f, 19.5f, 13f, 24f)
    private val lids = Path().apply {
        for (x in listOf(20f, 36f)) {
            moveTo(x, 42.5f)
            rQuadTo(3.5f, 3.5f, 7f, 0f)
        }
    }
    private val head = RectF(11f, 27f, 52f, 59f)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val ear = Paint(fill).apply {
        style = Paint.Style.STROKE
        strokeWidth = 11.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = ground }
    private val lid = Paint(eye).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
    }

    /** Draws it with its left top corner at the origin, `width` wide. */
    fun draw(canvas: Canvas, pose: Pose, width: Float) {
        canvas.save()
        canvas.scale(width / GRID_WIDTH, width / GRID_WIDTH)
        canvas.clipRect(0f, 0f, GRID_WIDTH, if (pose == Pose.HIDING) GRID_EARS else GRID_HEIGHT)
        canvas.translate(-6f, -2f)
        canvas.drawPath(if (pose == Pose.ASLEEP) earFoldedLeft else earUp, ear)
        canvas.drawPath(earFolded, ear)
        canvas.drawRoundRect(head, 16f, 16f, fill)
        if (pose == Pose.ASLEEP) {
            canvas.drawPath(lids, lid)
        } else {
            canvas.drawCircle(24f, 42f, 3.2f, eye)
            canvas.drawCircle(39f, 42f, 3.2f, eye)
        }
        canvas.restore()
    }
}

class Bunny(private val ui: Ui, private val pose: Pose, widthDp: Int = 56) : View(ui.context) {
    private val painter = BunnyPainter(ui.palette.plain.text, ui.palette.ground)
    private val long = ui.dp(widthDp).toFloat()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val high = (long * (if (pose == Pose.HIDING) GRID_EARS else GRID_HEIGHT) / GRID_WIDTH).toInt()
        if (pose == Pose.ASIDE) setMeasuredDimension(high, long.toInt()) else setMeasuredDimension(long.toInt(), high)
    }

    override fun onDraw(canvas: Canvas) {
        if (pose == Pose.ASIDE) {
            // turned to come in from the left edge, with the folded ear on top
            canvas.translate(width / 2f, height / 2f)
            canvas.rotate(90f)
            canvas.scale(-1f, 1f)
            canvas.translate(-height / 2f, -width / 2f)
        }
        painter.draw(canvas, pose, long)
    }
}

/**
 * A look in miniature, without a word in it: the bunny over a card or a panel, and bars where the
 * reminders are. It is drawn in that look's own colours.
 */
class LookPreview(private val ui: Ui, private val shown: Look) : View(ui.context) {
    private val palette = Palette.of(shown)
    private val bunny = BunnyPainter(palette.plain.text, palette.ground)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), ui.dp(152))

    private fun Canvas.bar(color: Int, left: Number, top: Number, right: Number, bottom: Number, radius: Number) {
        shape.set(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
        paint.style = Paint.Style.FILL
        paint.color = color
        drawRoundRect(shape, radius.toFloat(), radius.toFloat(), paint)
    }

    override fun onDraw(canvas: Canvas) {
        val unit = resources.displayMetrics.density
        val w = width / unit
        canvas.scale(unit, unit)
        canvas.bar(palette.ground, 0, 0, w, 152, RADIUS)
        canvas.save()
        canvas.translate(18f, 10f)
        bunny.draw(canvas, Pose.AWAKE, 30f)
        canvas.restore()
        val top = 10f + 30f * GRID_HEIGHT / GRID_WIDTH
        val titles = listOf(38f, 46f, 34f, 52f)
        if (shown == Look.POCKET) {
            canvas.bar(palette.accent, 10, top, w - 10, top + 32, 7)
            canvas.bar(palette.onAccent, 20, top + 13, 62, top + 19, 3)
            canvas.bar(palette.onAccent, w - 44, top + 11, w - 20, top + 21, 3)
            for (i in 0..2) row(canvas, w, top + 37 + i * 22, titles[i + 1], palette.plain.text, 2.5f)
        } else {
            canvas.bar(palette.card, 10, top, w - 10, 142, 7)
            val high = (142 - top) / 4
            for (i in 0..3) {
                if (i > 0) canvas.bar(palette.rule, 20, top + i * high, w - 20, top + i * high + 1, 0)
                row(canvas, w, top + i * high + (high - 22) / 2, titles[i], if (i == 0) palette.accent else palette.plain.text, 5f)
            }
        }
    }

    /** A box to tick, a title and a time left, in 22 units of height. */
    private fun row(canvas: Canvas, w: Float, top: Float, title: Float, time: Int, boxRadius: Float) {
        shape.set(20.75f, top + 6.75f, 29.25f, top + 15.25f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = palette.box
        canvas.drawRoundRect(shape, boxRadius, boxRadius, paint)
        canvas.bar(palette.plain.text, 37, top + 8.5f, 37 + title, top + 13.5f, 2.5f)
        canvas.bar(time, w - 34, top + 8.5f, w - 20, top + 13.5f, 2.5f)
    }
}
