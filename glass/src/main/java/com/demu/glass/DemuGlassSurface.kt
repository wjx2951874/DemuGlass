package com.demu.glass

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * 自研柔光玻璃着色器（AGSL，Android 13 / API 33 起可用）。
 *
 * 链路：
 *   1. 圆角矩形 SDF 出轮廓，clamp(0.5 - sd) 自带抗锯齿 alpha；
 *   2. 由 SDF 反推倒角剖面 profile = sqrt(1-(1-x)^2)（圆柱形），x = -sd / edge；
 *   3. 法线：直边取轴向、角部取径向；
 *   4. 按法线把折射源采样坐标外推 (1-profile)*depth，边缘内容被“挤压”进来；
 *   5. 依据 normal·lightDir 在倒角带叠一圈高光；
 *   6. 混白 tint、按 y 高度压暗，最后输出预乘 alpha。
 */
private const val GLASS_AGSL = """
uniform shader uContent;
uniform float2 uSize;
uniform float  uRadius;
uniform float  uEdge;
uniform float  uDepth;
uniform float2 uOrigin;
uniform float4 uTint;
uniform float  uDarken;
uniform float  uRim;
uniform float3 uLightDir;

float2 edgeNormal(float2 q, float2 d) {
    if (d.x > 0.0 && d.y > 0.0) { return normalize(q); }
    if (d.y > 0.0) { return float2(0.0, sign(q.y)); }
    if (d.x > 0.0) { return float2(sign(q.x), 0.0); }
    return float2(0.0, 0.0);
}

half4 main(float2 c) {
    float2 halfSize = uSize * 0.5;
    float2 q = c - halfSize;
    float2 d = abs(q) - (halfSize - float2(uRadius));
    float sdf = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - uRadius;
    float alpha = clamp(0.5 - sdf, 0.0, 1.0);
    if (alpha <= 0.0) { return half4(0.0); }

    float x = clamp(-sdf / max(uEdge, 1.0), 0.0, 1.0);
    float profile = sqrt(clamp(1.0 - (1.0 - x) * (1.0 - x), 0.0, 1.0));
    float2 dir = edgeNormal(q, d);

    float2 uv = c + uOrigin + dir * ((1.0 - profile) * uDepth);
    float3 col = uContent.eval(uv).rgb;

    float rimMask = smoothstep(0.70, 1.0, 1.0 - x);
    float3 n3 = normalize(float3(dir.x, dir.y, 1.0));
    float lit = max(dot(n3, normalize(uLightDir)), 0.0);
    col = col + col * (uRim * lit * rimMask);

    col = mix(col, uTint.rgb, uTint.a);

    float v = c.y / max(uSize.y, 1.0);
    col = col * (1.0 - uDarken * v);

    col = clamp(col, 0.0, 1.0);
    return half4(col * alpha, alpha);
}
"""

/**
 * 光源的 Z 分量。
 *
 * 系统材质的入射光向是 (-0.4, 0.6, -0.8)（指向屏幕内部），而着色器里法线取 (dir.x, dir.y, 1)
 * 朝向观察者；两者异侧会让 `dot(normal, lightDir)` 恒为负、高光永远不亮。这里取 +0.8 让光与法线
 * 同侧，高光才会落在朝光的那半圈边缘，视觉上与原材质一致。
 */
private const val LIGHT_Z = 0.8f

internal fun isRuntimeShaderAvailable(): Boolean = Build.VERSION.SDK_INT >= 33

internal fun radiusPxFor(
    shape: DemuGlassShape,
    widthPx: Float,
    heightPx: Float,
    density: Density,
): Float {
    val half = minOf(widthPx, heightPx) / 2f
    if (half <= 0f) return 0f
    val raw = when (shape) {
        is DemuGlassShape.Rounded -> with(density) { shape.radius.toPx() }
        DemuGlassShape.Capsule, DemuGlassShape.Circle -> half
    }
    return raw.coerceIn(0f, half)
}

private class OriginHolder {
    var x: Float = 0f
    var y: Float = 0f

    fun set(offset: Offset) {
        x = offset.x
        y = offset.y
    }
}

/**
 * shader / Paint 按「宽 × 高 × 圆角（+ 折射源身份）」缓存。
 *
 * 滚动、重组时命中缓存，不重建 shader；参数变化只重设 uniform；
 * 每帧真正变化的只有 uOrigin（控件在 root 中的位置）。
 */
private class DemuGlassPaintCache {
    private class Entry(val shader: RuntimeShader, val paint: Paint)

    private val entries = HashMap<String, Entry>()
    private var uniformsKey: String? = null

    fun paint(
        backdrop: DemuGlassBackdrop,
        style: DemuGlassStyle,
        widthPx: Float,
        heightPx: Float,
        radiusPx: Float,
        density: Density,
        origin: OriginHolder,
    ): Paint? {
        val sizeKey = "${widthPx.toInt()}|${heightPx.toInt()}|${radiusPx.toInt()}|${System.identityHashCode(backdrop)}"
        var entry = entries[sizeKey]
        if (entry == null) {
            entry = runCatching {
                val shader = RuntimeShader(GLASS_AGSL)
                shader.setInputShader("uContent", backdrop.shader)
                Entry(
                    shader = shader,
                    paint = Paint().apply {
                        isAntiAlias = false
                        this.shader = shader
                    },
                )
            }.getOrNull() ?: return null
            entries[sizeKey] = entry
        }

        val key = buildString {
            append(style.edge.value).append('|')
            append(style.depth.value).append('|')
            append(style.tint.value).append('|')
            append(style.tintAlpha).append('|')
            append(style.darken).append('|')
            append(style.rim).append('|')
            append(style.light.x).append('|').append(style.light.y).append('|')
            append(radiusPx.toInt()).append('|')
            append(widthPx.toInt()).append('x').append(heightPx.toInt()).append('|')
            append(density.density)
        }
        if (uniformsKey != key) {
            entries.values.forEach { applyUniforms(it.shader, style, widthPx, heightPx, radiusPx, density) }
            uniformsKey = key
        }

        entry.shader.setFloatUniform("uOrigin", origin.x, origin.y)
        return entry.paint
    }

    private fun applyUniforms(
        shader: RuntimeShader,
        style: DemuGlassStyle,
        widthPx: Float,
        heightPx: Float,
        radiusPx: Float,
        density: Density,
    ) {
        shader.setFloatUniform("uSize", widthPx, heightPx)
        shader.setFloatUniform("uRadius", radiusPx)
        shader.setFloatUniform("uEdge", with(density) { style.edge.toPx() }.coerceAtLeast(1f))
        shader.setFloatUniform("uDepth", with(density) { style.depth.toPx() })
        shader.setFloatUniform(
            "uTint",
            style.tint.red,
            style.tint.green,
            style.tint.blue,
            style.tintAlpha.coerceIn(0f, 1f),
        )
        shader.setFloatUniform("uDarken", style.darken.coerceIn(0f, 1f))
        shader.setFloatUniform("uRim", style.rim)
        shader.setFloatUniform("uLightDir", style.light.x, style.light.y, LIGHT_Z)
    }
}

/**
 * 给任意控件铺玻璃。
 *
 * 反射源 [backdrop] 建议在页面级 [rememberDemuGlassBackdrop] 一次，往下传；
 * 传 null、或设备 < API 33、或运行时创建 shader 失败时，自动走仿玻璃分支。
 *
 * 不要在外层再叠 `Modifier.clip`：着色器自己输出抗锯齿 alpha，套 clip 会出现硬边。
 */
@Composable
fun Modifier.demuGlass(
    style: DemuGlassStyle = DemuGlassStyle(),
    shape: DemuGlassShape = DemuGlassShape.Rounded(24.dp),
    backdrop: DemuGlassBackdrop? = rememberDemuGlassBackdrop(style.sourceWidth),
): Modifier {
    val density = LocalDensity.current
    val origin = remember { OriginHolder() }
    val cache = remember { DemuGlassPaintCache() }

    val source = backdrop
    if (!isRuntimeShaderAvailable() || source == null) {
        return this.drawBehind { drawDemuGlassFallback(shape, style, density) }
    }

    return this
        .onGloballyPositioned { origin.set(it.positionInRoot()) }
        .drawBehind {
            val radiusPx = radiusPxFor(shape, size.width, size.height, density)
            val paint = cache.paint(
                backdrop = source,
                style = style,
                widthPx = size.width,
                heightPx = size.height,
                radiusPx = radiusPx,
                density = density,
                origin = origin,
            )
            if (paint == null) {
                drawDemuGlassFallback(shape, style, density)
            } else {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                }
            }
        }
}

/** 仿玻璃兜底：半透明白 + 1px 白描边 + 对应圆角；低版本与无壁纸时都用它，不白屏不崩。 */
internal fun DrawScope.drawDemuGlassFallback(
    shape: DemuGlassShape,
    style: DemuGlassStyle,
    density: Density,
) {
    val tint = style.tint.copy(alpha = style.tintAlpha.coerceIn(0f, 1f))
    val border = Color.White.copy(alpha = 0.12f)
    when (shape) {
        DemuGlassShape.Circle -> {
            val r = size.minDimension / 2f
            drawCircle(color = tint, radius = r)
            drawCircle(color = border, radius = r, style = Stroke(width = 1f))
        }
        else -> {
            val radius = radiusPxFor(shape, size.width, size.height, density)
            val corner = CornerRadius(radius)
            drawRoundRect(color = tint, size = size, cornerRadius = corner)
            drawRoundRect(
                color = border,
                size = size,
                cornerRadius = corner,
                style = Stroke(width = 1f),
            )
        }
    }
}
