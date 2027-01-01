package ru.moyapraktika.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
internal fun PracticeBrandMark(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(25.dp),
        color = Color(0xFF182B3A)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val navy = Color(0xFF10294B)
            val white = Color(0xFFFFFCF6)
            val teal = Color(0xFF19C9B4)
            // Piano body and ivory keys.
            drawRoundRect(navy, topLeft = Offset(w * .13f, h * .37f), size = Size(w * .72f, h * .48f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * .12f))
            drawRoundRect(white, topLeft = Offset(w * .19f, h * .48f), size = Size(w * .60f, h * .30f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * .035f))
            for (i in 1..3) {
                val xx = w * (.19f + i * .15f)
                drawLine(navy, Offset(xx, h * .49f), Offset(xx, h * .77f), strokeWidth = w * .018f)
            }
            for (i in 0..3) {
                val xx = w * (.27f + i * .135f)
                drawRoundRect(navy, Offset(xx, h * .46f), Size(w * .075f, h * .19f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * .012f))
            }
            // Rising practice ribbon.
            val ribbon = Path().apply {
                moveTo(w * .10f, h * .77f)
                cubicTo(w * .34f, h * .96f, w * .77f, h * .79f, w * .88f, h * .42f)
                cubicTo(w * .94f, h * .63f, w * .76f, h * .91f, w * .43f, h * .94f)
                cubicTo(w * .28f, h * .95f, w * .16f, h * .88f, w * .10f, h * .77f)
                close()
            }
            drawPath(ribbon, Brush.linearGradient(listOf(Color(0xFF087D91), teal), Offset(w * .15f, h), Offset(w * .9f, h * .35f)))
            // Small achievement sparkle.
            val cx = w * .79f
            val cy = h * .23f
            val sparkle = Path().apply {
                moveTo(cx, cy - h * .13f)
                quadraticTo(cx + w * .025f, cy - h * .025f, cx + w * .13f, cy)
                quadraticTo(cx + w * .025f, cy + h * .025f, cx, cy + h * .13f)
                quadraticTo(cx - w * .025f, cy + h * .025f, cx - w * .13f, cy)
                quadraticTo(cx - w * .025f, cy - h * .025f, cx, cy - h * .13f)
                close()
            }
            drawPath(sparkle, Brush.linearGradient(listOf(Color(0xFF8AF4E5), teal), Offset(cx - w * .1f, cy), Offset(cx + w * .1f, cy)))
        }
    }
}
