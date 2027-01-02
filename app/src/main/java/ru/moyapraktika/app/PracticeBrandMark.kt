package ru.moyapraktika.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.unit.dp

@Composable
internal fun PracticeBrandMark(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF17324D)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(
                width = w * 0.075f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )

            // Minimal intertwined Cyrillic МП monogram: no piano keys or note glyph.
            val m = Path().apply {
                moveTo(w * 0.19f, h * 0.77f)
                lineTo(w * 0.19f, h * 0.25f)
                lineTo(w * 0.43f, h * 0.51f)
                lineTo(w * 0.57f, h * 0.34f)
                lineTo(w * 0.57f, h * 0.77f)
            }
            drawPath(m, Color(0xFFF7FBFC), style = stroke)

            val p = Path().apply {
                moveTo(w * 0.57f, h * 0.77f)
                lineTo(w * 0.57f, h * 0.25f)
                lineTo(w * 0.76f, h * 0.25f)
                cubicTo(w * 0.91f, h * 0.25f, w * 0.91f, h * 0.51f, w * 0.76f, h * 0.51f)
                lineTo(w * 0.57f, h * 0.51f)
            }
            drawPath(p, Color(0xFF20C6B8), style = stroke)
        }
    }
}
