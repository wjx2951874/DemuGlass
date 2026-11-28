package com.demu.glass.sample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.demu.glass.DemuGlassBackdrop
import com.demu.glass.DemuGlassBar
import com.demu.glass.DemuGlassIconButton
import com.demu.glass.DemuGlassShape
import com.demu.glass.DemuGlassStyle
import com.demu.glass.demuGlass
import java.util.Locale

class SampleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SampleScreen()
            }
        }
    }
}

@Composable
private fun SampleScreen() {
    val context = LocalContext.current
    val backdrop = remember(context) { buildSampleBackdrop(context) }

    var depthDp by remember { mutableFloatStateOf(10f) }
    var tintAlpha by remember { mutableFloatStateOf(0.10f) }
    var darken by remember { mutableFloatStateOf(0.14f) }
    var forceFallback by remember { mutableStateOf(false) }

    val style = DemuGlassStyle(
        edge = 6.dp,
        depth = depthDp.dp,
        tintAlpha = tintAlpha,
        darken = darken,
        rim = 1.4f,
    )
    val usedBackdrop = if (forceFallback) null else backdrop

    Box(Modifier.fillMaxSize()) {
        Image(
            bitmap = backdrop.bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DemuGlassIconButton(onClick = {}, style = style, backdrop = usedBackdrop) {
                    Text("‹", fontSize = 22.sp, color = Color.White)
                }
                DemuGlassIconButton(onClick = {}, style = style, backdrop = usedBackdrop) {
                    Text("⋯", fontSize = 22.sp, color = Color.White)
                }
            }

            DemuGlassBar(
                modifier = Modifier.fillMaxWidth(),
                style = style,
                backdrop = usedBackdrop,
                contentPadding = 14.dp,
            ) {
                Text("‹", fontSize = 18.sp, color = Color.White)
                Spacer(Modifier.width(18.dp))
                Text("今天", fontSize = 16.sp, color = Color.White, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("›", fontSize = 18.sp, color = Color.White)
                Spacer(Modifier.width(18.dp))
                Text("⋯", fontSize = 16.sp, color = Color.White)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .demuGlass(
                        style = style.copy(edge = 7.dp, depth = (depthDp + 2f).dp),
                        shape = DemuGlassShape.Rounded(24.dp),
                        backdrop = usedBackdrop,
                    )
                    .padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("高等数学 A", fontSize = 20.sp, color = Color.White)
                    Text("08:00 - 09:40 · 三教 401 · 张老师", fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
                    Text("下节课 10:00 大学物理 B（实验）", fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
                }
            }

            Spacer(Modifier.height(4.dp))

            Text("参数实时调节", fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f))
            ParamSlider("depth", depthDp, 0f..24f) { depthDp = it }
            ParamSlider("tintAlpha", tintAlpha, 0f..0.4f) { tintAlpha = it }
            ParamSlider("darken", darken, 0f..0.4f) { darken = it }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("强制仿玻璃兜底", fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f))
                Switch(checked = forceFallback, onCheckedChange = { forceFallback = it })
            }

            Spacer(Modifier.weight(1f))

            DemuGlassBar(
                modifier = Modifier.fillMaxWidth(),
                style = style,
                backdrop = usedBackdrop,
                contentPadding = 16.dp,
            ) {
                Text("◷", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 18.sp, color = Color.White)
                Text("☰", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 18.sp, color = Color.White)
                Text("⚙", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 18.sp, color = Color.White)
            }
        }
    }
}

@Composable
private fun ParamSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Text(
            text = "$label = ${String.format(Locale.US, "%.2f", value)}",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.7f),
        )
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

/**
 * 画一张和屏幕同构的低分辨率背景（渐变 + 彩色光斑），既作为页面背景，也作为折射源，
 * 保证「看到的」与「被折射的」是同一张图。
 */
private fun buildSampleBackdrop(context: Context): DemuGlassBackdrop {
    val dm = context.resources.displayMetrics
    val screenW = dm.widthPixels.toFloat().coerceAtLeast(320f)
    val screenH = dm.heightPixels.toFloat().coerceAtLeast(320f)

    val scale = 0.34f
    val w = (screenW * scale).toInt().coerceAtLeast(64)
    val h = (screenH * scale).toInt().coerceAtLeast(64)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    bg.shader = LinearGradient(
        0f, 0f, w.toFloat(), h.toFloat(),
        intArrayOf(0xFF0A1020.toInt(), 0xFF2B1B46.toInt(), 0xFF0E2C33.toInt()),
        null,
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

    data class Dot(val fx: Float, val fy: Float, val color: Int)

    val dots = listOf(
        Dot(0.16f, 0.18f, 0xFFE4574B.toInt()),
        Dot(0.76f, 0.30f, 0xFF3FBFA8.toInt()),
        Dot(0.28f, 0.58f, 0xFFF0C14B.toInt()),
        Dot(0.82f, 0.72f, 0xFF5C7CFA.toInt()),
        Dot(0.48f, 0.90f, 0xFFB56CF0.toInt()),
        Dot(0.60f, 0.05f, 0xFF7BE8D0.toInt()),
    )
    val radius = minOf(w, h) * 0.20f
    dots.forEach { dot ->
        val cx = w * dot.fx
        val cy = h * dot.fy
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(cx, cy, radius, dot.color, AColor.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, p)
    }

    return DemuGlassBackdrop.fromBitmap(bmp, screenW, screenH)
}
