package com.berry.osandroid.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import kotlin.math.cos
import kotlin.math.sin

/** Line icons drawn in a 24×24 grid; no icon font, no bundled drawables. */
enum class Glyph {
    Layers, Settings, Add, Play, Stop, Open, Back, Terminal, Folder, Info, Storage, Bolt,
    Chevron, Check, Close, Delete, Camera, Mic, Location, Memory, Cpu, Shield, Wifi, Image,
    Edit, Warning, More, Copy, Logs, Phone, Speed, Refresh, Lan, Tune, Eye,
}

@Composable
fun GlyphIcon(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = 24.dp,
) {
    Canvas(modifier.size(iconSize)) {
        val s = size.minDimension / 24f
        val st = Stroke(width = 2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val c = tint
        fun p(x: Number, y: Number) = Offset(x.toFloat() * s, y.toFloat() * s)
        fun line(x1: Number, y1: Number, x2: Number, y2: Number) =
            drawLine(c, p(x1, y1), p(x2, y2), st.width, StrokeCap.Round)
        fun rect(x: Number, y: Number, w: Number, h: Number, r: Number = 2f, fill: Boolean = false) {
            val xf = x.toFloat(); val yf = y.toFloat(); val wf = w.toFloat(); val hf = h.toFloat(); val rf = r.toFloat()
            if (fill) drawRoundRect(c, p(xf, yf), Size(wf * s, hf * s), CornerRadius(rf * s))
            else drawRoundRect(c, p(xf, yf), Size(wf * s, hf * s), CornerRadius(rf * s), style = st)
        }
        fun circle(x: Number, y: Number, r: Number, fill: Boolean = false) {
            val rf = r.toFloat() * s
            if (fill) drawCircle(c, rf, p(x, y)) else drawCircle(c, rf, p(x, y), style = st)
        }
        fun path(build: Path.() -> Unit, fill: Boolean = false, close: Boolean = true) {
            val q = Path().apply(build)
            if (close) q.close()
            if (fill) drawPath(q, c) else drawPath(q, c, style = st)
        }
        when (glyph) {
            Glyph.Layers -> {
                rect(3, 4, 18, 5, 2.2f, fill = true)
                rect(3, 10.5f, 18, 5, 2.2f)
                rect(3, 17, 18, 4, 2f)
            }
            Glyph.Settings -> {
                circle(12f, 12f, 8f)
                circle(12f, 12f, 3f, fill = true)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    line(
                        (12 + cos(a) * 8.0).toFloat(), (12 + sin(a) * 8.0).toFloat(),
                        (12 + cos(a) * 10.5).toFloat(), (12 + sin(a) * 10.5).toFloat(),
                    )
                }
            }
            Glyph.Add -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            Glyph.Play -> path({ moveTo(8 * s, 5 * s); lineTo(19 * s, 12 * s); lineTo(8 * s, 19 * s) }, fill = true)
            Glyph.Stop -> rect(6, 6, 12, 12, 2.5f, fill = true)
            Glyph.Open -> {
                path({ moveTo(4 * s, 9 * s); lineTo(4 * s, 4 * s); lineTo(9 * s, 4 * s) }, close = false)
                path({ moveTo(15 * s, 4 * s); lineTo(20 * s, 4 * s); lineTo(20 * s, 9 * s) }, close = false)
                path({ moveTo(20 * s, 15 * s); lineTo(20 * s, 20 * s); lineTo(15 * s, 20 * s) }, close = false)
                path({ moveTo(9 * s, 20 * s); lineTo(4 * s, 20 * s); lineTo(4 * s, 15 * s) }, close = false)
            }
            Glyph.Back -> {
                line(20f, 12f, 5f, 12f)
                path({ moveTo(11 * s, 6 * s); lineTo(5 * s, 12 * s); lineTo(11 * s, 18 * s) }, close = false)
            }
            Glyph.Terminal -> {
                rect(3, 5, 18, 14, 3f)
                path({ moveTo(7 * s, 10 * s); lineTo(10 * s, 12.5f * s); lineTo(7 * s, 15 * s) }, close = false)
                line(12.5f, 15f, 17f, 15f)
            }
            Glyph.Folder -> path({
                moveTo(3 * s, 7 * s); lineTo(3 * s, 18.5f * s); lineTo(21 * s, 18.5f * s)
                lineTo(21 * s, 8 * s); lineTo(11.5f * s, 8 * s); lineTo(9.5f * s, 5.5f * s)
                lineTo(3 * s, 5.5f * s); close()
            })
            Glyph.Info -> {
                circle(12f, 12f, 9f)
                circle(12f, 8f, 1.2f, fill = true)
                line(12f, 11f, 12f, 17f)
            }
            Glyph.Storage -> {
                rect(4, 4, 16, 4.5f, 2f)
                rect(4, 9.8f, 16, 4.5f, 2f)
                rect(4, 15.6f, 16, 4.5f, 2f)
                circle(7.6f, 6.25f, 1.0f, fill = true)
                circle(7.6f, 12.05f, 1.0f, fill = true)
                circle(7.6f, 17.85f, 1.0f, fill = true)
            }
            Glyph.Bolt -> path({
                moveTo(13 * s, 2 * s); lineTo(5 * s, 13.5f * s); lineTo(11 * s, 13.5f * s)
                lineTo(10 * s, 22 * s); lineTo(19 * s, 10 * s); lineTo(13 * s, 10 * s); close()
            }, fill = true)
            Glyph.Chevron -> path({ moveTo(9 * s, 5 * s); lineTo(15 * s, 12 * s); lineTo(9 * s, 19 * s) }, close = false)
            Glyph.Check -> path({ moveTo(5 * s, 12.5f * s); lineTo(10 * s, 17.5f * s); lineTo(19 * s, 6.5f * s) }, close = false)
            Glyph.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            Glyph.Delete -> {
                line(4f, 7f, 20f, 7f)
                path({ moveTo(9 * s, 7 * s); lineTo(9 * s, 4 * s); lineTo(15 * s, 4 * s); lineTo(15 * s, 7 * s) }, close = false)
                path({ moveTo(6 * s, 7 * s); lineTo(7 * s, 20 * s); lineTo(17 * s, 20 * s); lineTo(18 * s, 7 * s) }, close = false)
                line(10f, 11f, 10f, 17f)
                line(14f, 11f, 14f, 17f)
            }
            Glyph.Camera -> {
                rect(3, 7, 18, 13, 3f)
                circle(12f, 13.5f, 3.5f)
                path({ moveTo(8 * s, 7 * s); lineTo(9.5f * s, 4.5f * s); lineTo(14.5f * s, 4.5f * s); lineTo(16 * s, 7 * s) }, close = false)
            }
            Glyph.Mic -> {
                rect(9, 3, 6, 11, 3f)
                drawArc(c, 0f, 180f, false, p(5.5f, 6.5f), Size(13 * s, 13 * s), style = st)
                line(12f, 19.3f, 12f, 21.5f)
                line(8.5f, 21.5f, 15.5f, 21.5f)
            }
            Glyph.Location -> {
                circle(12f, 9.5f, 6.5f)
                path({ moveTo(7.5f * s, 14 * s); lineTo(16.5f * s, 14 * s); lineTo(12 * s, 22 * s) }, fill = true)
                circle(12f, 9.5f, 2.2f, fill = true)
            }
            Glyph.Memory -> {
                rect(5, 5, 14, 14, 2f)
                rect(9.5f, 9.5f, 5, 5, 1f, fill = true)
                for (v in listOf(8f, 12f, 16f)) {
                    line(v, 2f, v, 5f); line(v, 19f, v, 22f)
                    line(2f, v, 5f, v); line(19f, v, 22f, v)
                }
            }
            Glyph.Cpu -> {
                rect(5, 5, 14, 14, 3f)
                rect(9, 9, 6, 6, 1.2f)
                line(9f, 2.5f, 9f, 5f); line(15f, 2.5f, 15f, 5f)
                line(9f, 19f, 9f, 21.5f); line(15f, 19f, 15f, 21.5f)
            }
            Glyph.Shield -> {
                path({
                    moveTo(12 * s, 3 * s); lineTo(20 * s, 6 * s); lineTo(20 * s, 12 * s)
                    cubicTo(20 * s, 17 * s, 16.5f * s, 20.5f * s, 12 * s, 22 * s)
                    cubicTo(7.5f * s, 20.5f * s, 4 * s, 17 * s, 4 * s, 12 * s)
                    lineTo(4 * s, 6 * s); close()
                })
                path({ moveTo(8.5f * s, 12 * s); lineTo(11 * s, 14.5f * s); lineTo(15.5f * s, 9.5f * s) }, close = false)
            }
            Glyph.Wifi -> {
                fun arc(r: Float) = drawArc(c, 225f, 90f, false, p(12 - r, 18 - r), Size(2 * r * s, 2 * r * s), style = st)
                arc(10f); arc(6.5f)
                circle(12f, 18.2f, 1.3f, fill = true)
            }
            Glyph.Image -> {
                rect(3, 5, 18, 14, 3f)
                circle(8.5f, 10f, 1.6f, fill = true)
                path({
                    moveTo(5 * s, 17 * s); lineTo(10 * s, 12.5f * s); lineTo(13 * s, 15 * s)
                    lineTo(16 * s, 11.5f * s); lineTo(19 * s, 17 * s)
                }, close = false)
            }
            Glyph.Edit -> {
                path({ moveTo(14.5f * s, 5.5f * s); lineTo(18.5f * s, 9.5f * s); lineTo(8.5f * s, 19.5f * s); lineTo(4.5f * s, 20 * s); lineTo(5 * s, 16 * s) })
                line(12.5f, 7.5f, 16.5f, 11.5f)
            }
            Glyph.Warning -> {
                path({ moveTo(12 * s, 3.5f * s); lineTo(21.5f * s, 20 * s); lineTo(2.5f * s, 20 * s) })
                line(12f, 9f, 12f, 14.5f)
                circle(12f, 17.2f, 1.1f, fill = true)
            }
            Glyph.More -> {
                circle(5.5f, 12f, 1.6f, fill = true)
                circle(12f, 12f, 1.6f, fill = true)
                circle(18.5f, 12f, 1.6f, fill = true)
            }
            Glyph.Copy -> {
                rect(4.5f, 4, 11, 13, 2f)
                rect(8.5f, 8, 11, 12, 2f)
            }
            Glyph.Logs -> {
                rect(5, 3, 14, 18, 2.5f)
                line(8f, 8f, 16f, 8f); line(8f, 12f, 16f, 12f); line(8f, 16f, 13f, 16f)
            }
            Glyph.Phone -> {
                rect(7, 2, 10, 20, 3f)
                line(10.5f, 18.5f, 13.5f, 18.5f)
            }
            Glyph.Speed -> {
                drawArc(c, 150f, 240f, false, p(4, 6), Size(16 * s, 16 * s), style = st)
                line(12f, 14f, 16.5f, 9.5f)
                circle(12f, 14f, 1.3f, fill = true)
            }
            Glyph.Refresh -> {
                drawArc(c, 40f, 270f, false, p(4, 4), Size(16 * s, 16 * s), style = st)
                path({ moveTo(15.5f * s, 3.5f * s); lineTo(19.8f * s, 7.8f * s); lineTo(15.5f * s, 12f * s) }, close = false)
            }
            Glyph.Lan -> {
                circle(12f, 12f, 9f)
                line(3f, 12f, 21f, 12f)
                drawArc(c, 0f, 360f, false, p(7.5f, 3), Size(9 * s, 18 * s), style = st)
            }
            Glyph.Tune -> {
                line(4f, 7f, 20f, 7f); line(4f, 17f, 20f, 17f)
                circle(9f, 7f, 2.2f, fill = true); circle(15f, 17f, 2.2f, fill = true)
            }
            Glyph.Eye -> {
                path({
                    moveTo(2.5f * s, 12 * s)
                    cubicTo(6 * s, 6.5f * s, 18 * s, 6.5f * s, 21.5f * s, 12 * s)
                    cubicTo(18 * s, 17.5f * s, 6 * s, 17.5f * s, 2.5f * s, 12 * s)
                })
                circle(12f, 12f, 2.8f, fill = true)
            }
        }
    }
}
