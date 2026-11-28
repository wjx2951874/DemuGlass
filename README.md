# DemuGlass

自研柔光玻璃控件库：一块真正会“折射”的玻璃，给你的 Compose App 用。

A self-made, refraction-based glass material for Jetpack Compose — AGSL shader + ready-to-use
Compose controls, with a graceful fallback on devices without runtime shaders.

- 协议 **Apache-2.0**，可商用、可闭源接入
- 发布在 **JitPack**，`com.github.wjx2951874.DemuGlass:glass`
- 纯自研代码与着色器，**不引用任何第三方玻璃库**
- API 33+ 走真实折射；API 26–32 自动走仿玻璃兜底，不崩不白屏

---

## 目录

- [效果与截图](#效果与截图)
- [接入](#接入)
- [快速上手](#快速上手)
- [API 一览](#api-一览)
- [参数对照表](#参数对照表)
- [原理](#原理)
- [性能](#性能)
- [兜底](#兜底)
- [踩坑](#踩坑)
- [协议](#协议)

---

## 效果与截图

> 下面三张是**用同一套着色器数学离线渲染的算法预览**（scripts/render_preview.py，逐像素复现
> SDF / 倒角剖面 / 折射位移 / 高光 / 混白 / 压暗 / 预乘 alpha），用于在没有真机截图时核对观感；
> 真机效果请跑 `sample` 模块。

![圆形玻璃按钮](docs/preview-button.png)

![胶囊玻璃条](docs/preview-bar.png)

![圆角玻璃大卡](docs/preview-card.png)

## 接入

`settings.gradle.kts`：

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

模块 `build.gradle.kts`：

```kotlin
implementation("com.github.wjx2951874.DemuGlass:glass:1.0.0")
```

宿主需要有 Compose（本库声明的是 `implementation` 依赖，不锁版本、不传 BOM，宿主版本更高时
Gradle 自动取高版本）：

```kotlin
implementation("androidx.compose.ui:ui:1.7.5")
implementation("androidx.compose.foundation:foundation:1.7.5")
implementation("androidx.activity:activity-compose:1.9.3")
```

## 快速上手

```kotlin
// 1. 页面级准备一次折射源（读系统壁纸，自动降采样到 110px 宽）
val backdrop = rememberDemuGlassBackdrop()

// 2. 往下传给每个玻璃控件，不要各建一份
DemuGlassIconButton(onClick = {}, backdrop = backdrop) {
    Icon(Icons.Default.ArrowBack, null)
}

DemuGlassBar(backdrop = backdrop) {
    Text("‹")
    Text("今天", Modifier.weight(1f), textAlign = TextAlign.Center)
    Text("›")
}

// 3. 给任意控件铺玻璃
Box(
    Modifier
        .fillMaxWidth()
        .height(120.dp)
        .demuGlass(
            style = DemuGlassStyle(edge = 7.dp, depth = 12.dp, tintAlpha = 0.08f),
            shape = DemuGlassShape.Rounded(24.dp),
            backdrop = backdrop,
        )
)
```

如果你的背景不是系统壁纸（渐变、图片、实时截屏），可以自己造折射源：

```kotlin
val backdrop = DemuGlassBackdrop.fromBitmap(bitmap, screenWidthPx, screenHeightPx)
```

`backdrop.bitmap` 就是那张降采样位图，把它同屏铺成背景，「看到的」和「被折射的」才是同一张图。

## API 一览

```kotlin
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

sealed interface DemuGlassShape {
    data class Rounded(val radius: Dp) : DemuGlassShape
    data object Capsule : DemuGlassShape
    data object Circle : DemuGlassShape
}

@Composable fun rememberDemuGlassBackdrop(sourceWidth: Float = 110f): DemuGlassBackdrop?

@Composable fun Modifier.demuGlass(
    style: DemuGlassStyle = DemuGlassStyle(),
    shape: DemuGlassShape = DemuGlassShape.Rounded(24.dp),
    backdrop: DemuGlassBackdrop? = rememberDemuGlassBackdrop(style.sourceWidth),
): Modifier

@Composable fun DemuGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    style: DemuGlassStyle = DemuGlassStyle(edge = 4.dp, depth = 5.dp, tintAlpha = 0.12f, rim = 1.1f),
    backdrop: DemuGlassBackdrop? = rememberDemuGlassBackdrop(style.sourceWidth),
    content: @Composable BoxScope.() -> Unit,
)

@Composable fun DemuGlassBar(
    modifier: Modifier = Modifier,
    style: DemuGlassStyle = DemuGlassStyle(edge = 5.dp, depth = 7.dp, tintAlpha = 0.10f),
    backdrop: DemuGlassBackdrop? = rememberDemuGlassBackdrop(style.sourceWidth),
    contentPadding: Dp = 6.dp,
    content: @Composable RowScope.() -> Unit,
)
```

所有参数只走 uniform：改 `DemuGlassStyle` 不会重建位图、不会重建 Modifier，滑杆拖起来是顺的。

## 参数对照表

| 控件 | edge（倒角带） | depth（折射位移） | tintAlpha（混白） | rim（高光） |
| --- | --- | --- | --- | --- |
| 圆形按钮 42dp | 4dp | 5dp | 0.12 | 1.1 |
| 胶囊条（底栏 / 日期条） | 5dp | 7dp | 0.10 | 1.2 |
| 圆角大卡 24dp | 7dp | 10–12dp | 0.06–0.10 | 1.2–1.4 |

手感口诀：

- 想让玻璃更“通透”，降 `tintAlpha`（0.06 通透 / 0.16 奶白），别乱加 `depth`；
- 想让边缘更“厚”，加 `depth` 和 `edge`，但 `edge` 超过控件短边 1/3 会糊成一圈；
- 想让玻璃更“沉”，加 `darken`；想让高光更“亮”，加 `rim`，`rim > 2` 会假。

## 原理

```
1. 圆角矩形 SDF：sd = length(max(d,0)) + min(max(d.x,d.y),0) - radius
   alpha = clamp(0.5 - sd)          ← 自带 1px 抗锯齿，不要再套 Modifier.clip
2. 倒角剖面：x = -sd / edge，profile = sqrt(1 - (1-x)^2)   ← 圆柱形倒角
3. 法线：直边取轴向、角部取径向（edgeNormal）
4. 折射：采样 uv = 屏幕坐标 + 法线 * ((1 - profile) * depth)
   倒角外侧 profile→0，位移最大，背景被“吸”进边缘；内侧 profile→1，采样回正
5. 高光：rimMask = smoothstep(0.70,1.0,1-x)，lit = max(dot(normal, lightDir),0)
   col += col * rim * lit * rimMask
   （法线取 (dir.x, dir.y, 1) 朝向观察者，所以光源 uniform 的 z 取 +0.8 与法线同侧；
     若照抄系统材质的 -0.8，dot 恒为负，高光会全程不亮。）
6. 调色：mix(col, tint, tintAlpha)，再按高度压暗 col *= 1 - darken*(y/h)
7. 输出预乘 alpha：half4(col*alpha, alpha)
```

折射源是**一张 110px 宽的低分辨率位图**，靠双线性放大天然产生模糊，因此不需要每帧做高斯，
也不需要金字塔。面板特别大（>1200dp）时再把 `sourceWidth` 调到 160，仍然比实时模糊便宜。

## 性能

- `RuntimeShader` 与 `Paint` 按「宽 × 高 × 圆角 × 折射源身份」缓存，滚动、重组时命中缓存，
  **不会每帧 new shader**；
- 每帧真正更新的只有 `uOrigin`（控件在 root 中的位置，`positionInRoot` 取，单位 px），
  让折射随控件移动而移动；
- 参数变化只重设 uniform，不重建任何图形对象；
- 折射源在页面级 `remember` 一次，所有控件共享同一张 `BitmapShader`。

## 兜底

三种情况都会自动走「半透明白 + 1px 白描边 + 对应圆角」的仿玻璃分支：

1. 设备 < API 33（没有 `android.graphics.RuntimeShader`）；
2. `RuntimeShader` 创建抛异常（个别 ROM 裁剪了 AGSL）；
3. 壁纸读不到（`WallpaperManager.drawable` 返回 null 或抛异常），或调用方显式传 `backdrop = null`。

仿玻璃分支**不白屏、不崩溃**，排版与文字颜色一致，只是没有折射。要验证它，跑 sample 里
「强制仿玻璃兜底」开关即可。

## 踩坑

1. `RuntimeShader` 只在 **API 33+** 存在，低版本必须兜底，否则真机直接崩；
2. 壁纸在部分 ROM（HyperOS、部分定制系统）可能读不到，`WallpaperManager.drawable` 一定要
   `try/catch`，拿到 null 就走兜底；
3. `uOrigin` 必须用 `positionInRoot`；祖先有 `graphicsLayer` 缩放/平移时坐标系会偏，需要自己补变换；
4. **不要**在外层再套 `Modifier.clip`：着色器自己输出抗锯齿 alpha，套 clip 会出现硬边；
   也正因如此，`DemuGlassIconButton` 的点击反馈没有用矩形涟漪，避免方角漏出；
5. 同尺寸 shader 可以共享，但**尺寸变了必须换 key**，否则 uniform 互相覆盖；
6. 独立仓库 `assembleRelease` 需要完整下载 `.aar` 依赖；离线环境只有 `.jar` 缓存会失败，
   别把离线缓存问题误判成代码问题；
7. AGSL 的 `half4` 返回值是**预乘 alpha**，漏乘边缘会发灰；
8. 折射源位图必须与屏幕同构（宽高比一致），否则边缘折射的方向会跟内容错位。

## 协议

```
Copyright 2026 wjx2951874

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0
```

本库代码与着色器均为自研实现，未参考、未翻译、未改写任何 AGPL 第三方玻璃库的源码。
材质数值（倒角宽度、折射厚度、光源方向量级）取自 HyperOS 4 系统材质的事实参数。
