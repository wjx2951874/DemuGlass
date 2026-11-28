# Changelog

## 1.0.1 — 2026-11-28

修正发布链路。

### 修复

- JitPack 构建成功后报 `No build artifacts found`：补 `maven-publish`，`jitpack.yml` 的 install 改为
  `./gradlew :glass:publishToMavenLocal`，坐标 `com.github.wjx2951874.DemuGlass:glass:1.0.1`。
- 着色器光源 uniform 的 z 分量取正，使 `dot(normal, lightDir)` 不再恒为负，边缘高光真正可见。

## 1.0.0 — 2026-11-28

首个发布版本。

### 新增

- `DemuGlassStyle`：玻璃参数模型（`edge` / `depth` / `tint` / `tintAlpha` / `darken` / `rim` /
  `light` / `sourceWidth`）。
- `DemuGlassShape`：`Rounded(radius)` / `Capsule` / `Circle`，统一由圆角矩形 SDF 表达。
- `RememberDemuGlassBackdrop`：读系统壁纸、降采样到 110px 宽作为折射源；读不到返回 `null`。
- `DemuGlassBackdrop.fromBitmap(...)`：自定义折射源（渐变、图片、实时截屏）。
- `Modifier.demuGlass(style, shape, backdrop)`：给任意控件铺玻璃。
- `DemuGlassIconButton`：圆形玻璃按钮。
- `DemuGlassBar`：胶囊玻璃条。
- `sample` 模块：五个控件 + 三个实时参数滑杆 + 强制兜底开关。

### 性能

- shader / Paint 按「宽 × 高 × 圆角 × 折射源」缓存，重组不重建；
- 每帧只更新 `uOrigin` 一个 uniform；
- 折射源为 110px 宽低分辨率位图，靠双线性放大出模糊，无实时高斯。

### 兜底

- API < 33、`RuntimeShader` 创建失败、壁纸读不到：自动走半透明白 + 1px 描边的仿玻璃，不崩不白屏。
