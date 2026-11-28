package com.demu.glass

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 玻璃材质参数。
 *
 * 默认值来自 HyperOS 4 的系统材质（ior≈3.0 / 倒角 50px / 厚度 80px / 光向 (-0.4,0.6,-0.8)），
 * 换算成 dp 后即为下表。所有参数只走 uniform，运行期改参数不会重建位图或 Modifier。
 *
 * @property edge 倒角带宽度，决定折射和高光的作用范围。
 * @property depth 折射位移最大值，越大边缘“挤压”越明显。
 * @property tint 混入的染色，通常是白色。
 * @property tintAlpha 混白比例：0.06 通透，0.10 默认，0.16 奶白。
 * @property darken 底部压暗系数，让玻璃有厚度感。
 * @property rim 边缘高光强度。
 * @property light 光源方向（XY 平面，Z 固定朝屏幕内部）。
 * @property sourceWidth 折射源壁纸的降采样宽度（px），越小越模糊也越省。
 */
data class DemuGlassStyle(
    val edge: Dp = 5.dp,
    val depth: Dp = 8.dp,
    val tint: Color = Color.White,
    val tintAlpha: Float = 0.10f,
    val darken: Float = 0.14f,
    val rim: Float = 1.2f,
    val light: Offset = Offset(-0.4f, 0.6f),
    val sourceWidth: Float = 110f,
)

/** 玻璃轮廓。所有形状都由同一个圆角矩形 SDF 表达，胶囊/圆形只是半径取到极限。 */
sealed interface DemuGlassShape {
    data class Rounded(val radius: Dp) : DemuGlassShape

    data object Capsule : DemuGlassShape

    data object Circle : DemuGlassShape
}

/**
 * 一份可复用的折射源：低分辨率位图 + 屏幕坐标到纹理坐标的映射。
 *
 * 页面级 remember 一次，往下传给所有玻璃控件共享；不要每个控件各建一份。
 */
class DemuGlassBackdrop internal constructor(
    internal val shader: BitmapShader,
    internal val screenWidth: Float,
    internal val screenHeight: Float,
    /** 折射源位图，方便宿主把它同屏绘制成背景，保证“看到的”和“折射的”是同一张图。 */
    val bitmap: Bitmap,
) {
    companion object {
        /**
         * 用任意位图做折射源，位图会被视作铺满 [screenWidthPx] × [screenHeightPx]。
         *
         * 适合宿主自己渲染背景（渐变 + 色块、实时截屏）而不是读系统壁纸的场景。
         */
        fun fromBitmap(
            bitmap: Bitmap,
            screenWidthPx: Float,
            screenHeightPx: Float,
        ): DemuGlassBackdrop {
            require(screenWidthPx > 0f && screenHeightPx > 0f) {
                "screenWidthPx/screenHeightPx must be > 0"
            }
            require(bitmap.width > 0 && bitmap.height > 0) { "bitmap is empty" }
            val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            shader.setLocalMatrix(
                Matrix().apply {
                    setScale(bitmap.width / screenWidthPx, bitmap.height / screenHeightPx)
                },
            )
            return DemuGlassBackdrop(shader, screenWidthPx, screenHeightPx, bitmap)
        }
    }
}

/**
 * 读取系统壁纸作为折射源，降采样到 [sourceWidth]。
 *
 * 读不到（部分 ROM 限制壁纸访问、或进程刚启动）时返回 null，控件自动退回仿玻璃分支，不会崩。
 */
@Composable
fun rememberDemuGlassBackdrop(sourceWidth: Float = 110f): DemuGlassBackdrop? {
    val context = LocalContext.current
    return remember(context, sourceWidth) { buildWallpaperBackdrop(context, sourceWidth) }
}

private fun buildWallpaperBackdrop(context: Context, sourceWidth: Float): DemuGlassBackdrop? =
    runCatching {
        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels.toFloat()
        val screenH = dm.heightPixels.toFloat()
        if (screenW <= 0f || screenH <= 0f) return@runCatching null

        val drawable = WallpaperManager.getInstance(context).drawable ?: return@runCatching null

        val w = sourceWidth.coerceAtLeast(8f)
        val h = (w * screenH / screenW).coerceAtLeast(1f)
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF141821.toInt())
        drawable.setBounds(0, 0, bmp.width, bmp.height)
        drawable.draw(canvas)

        DemuGlassBackdrop.fromBitmap(bmp, screenW, screenH)
    }.getOrNull()
