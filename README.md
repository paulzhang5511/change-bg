# change-bg

Rust 实现的**跨平台（Android / PC）本地 AI 图片背景替换**方案：显著性分割模型（ONNX Runtime）→ alpha 蒙版 → 背景合成。所有推理在本地完成，不上传任何图片，无需 Python / GPU。**模型全部为 Apache-2.0 开源权重，可商用。**

## 工程结构（Cargo workspace）

```
crates/
  change-bg-core/   算法核心库，零平台依赖，Android 与 PC 共用
    model.rs        模型注册表（预处理参数/下载源）+ 自动下载（hf-mirror 优先）
    segment.rs      ONNX 推理 → alpha 蒙版（min-max 归一化、尺寸还原、边缘羽化）
    compose.rs      纯色 / 图片（cover 裁剪）/ 透明底合成
    process.rs      高层流水线（CLI 与 FFI 共用），支持复用 Segmenter 批量处理
  change-bg-cli/    PC 命令行（静态链接 ONNX Runtime，构建时自动下载）
  change-bg-ffi/    C ABI + JNI 绑定（cdylib/staticlib）
  cherry-render/    App 侧 2D 画布（vello 0.4）：GPU(vello_gpu/wgpu 30) + CPU(vello_cpu) 双后端
android/            ChangeBg.kt 封装、jniLibs 产物、接入文档（android/README.md）
scripts/build-android.sh   cargo-ndk 交叉编译 arm64-v8a / armeabi-v7a / x86_64
```

## 模型（均可商用）

| 模型 | 许可 | 输入 | 体积 | 适用 |
|---|---|---|---|---|
| `birefnet`（**复杂背景首选**） | MIT | 1024² | 930MB | 发丝/复杂背景质量最好，PC 端推荐 |
| `birefnet-lite`（默认） | MIT | 1024² | 214MB | 体积/质量折中，简单背景近乎等同完整版 |
| `rmbg-1.4` | CC BY-NC ❌ | 1024² | 176MB | 商业模型对照（质量好、比 BiRefNet 快 10 倍），商用需授权 |
| `isnet-general-use` | Apache-2.0 | 1024² | 170MB | 速度/质量均衡（实测颈部易出白斑，不推荐） |
| `u2net` | Apache-2.0 | 320² | 168MB | 快速，复杂背景易出灰雾 |
| `u2netp` | Apache-2.0 | 320² | 4.4MB | **Android 首选**、快速预览 |
| `mvanet` | MIT | 1024² | 135MB（int8） | DIS5K SOTA，综合不错但边缘偏硬、有暗晕 |
| `ormbg` | Apache-2.0 | 1024² | 168MB | 人像优化、速度极快（1.9s），长发细丝有丢失 |

下载源（代码内置自动下载，hf-mirror 优先、官方兜底）：

- BiRefNet 系：`https://hf-mirror.com/onnx-community/BiRefNet_lite-ONNX/resolve/main/onnx/model.onnx`（完整版同理 `BiRefNet-ONNX`）
- MVANet：`https://hf-mirror.com/onnx-community/MVANet-ONNX/resolve/main/onnx/model_quantized.onnx`
- ORMBG：`https://hf-mirror.com/onnx-community/ormbg-ONNX/resolve/main/onnx/model.onnx`
- 其余：`https://hf-mirror.com/tomjackson2023/rembg/resolve/main/<file>.onnx`

## 边缘质量处理

- **颜色去污（defringe，默认开启）**：边缘半透明像素混有原背景色（白底图换深色背景会出现白晕）。合成前用低 alpha 区域估计原背景色 B，反解真实前景色 `F = (I − (1−a)·B) / a`，再做 alpha 合成。背景色按 **16×16 网格分区估计 + 双线性插值**，因此渐变/虚化背景也不会因用错背景色而偏色。复杂背景若仍见偏色，可用 `--no-defringe` 关闭。
- **羽化**：`--feather N` 可选柔化边缘。
- 模型选型对质量影响最大：复杂背景/发丝场景用 BiRefNet 系；U2Net 系在复杂背景下可能出现灰雾状半透明残留。

## PC 使用

```bash
cargo build --release -p change-bg-cli

./target/release/change-bg in.jpg -o out.png --color "#F8C8DC"          # 纯色（默认 birefnet-lite）
./target/release/change-bg in.jpg -o out.jpg --bg-image beach.jpg --model-kind u2net
./target/release/change-bg in.jpg -o cutout.png --transparent --model-kind u2netp
./target/release/change-bg in.jpg -o mask.png --matte
# 可选：--feather 2 羽化边缘；--model 指定自定义 ONNX 文件
```

作为 Rust 库嵌入：

```rust
use change_bg_core::*;
let model = ensure_model(cache_dir, ModelKind::U2Netp, None)?;
let mut seg = Segmenter::new(&model, ModelKind::U2Netp)?;
// 批量复用 seg，避免重复加载模型
let stats = process::process_with(&mut seg, input, output, &OutputMode::Color("#F8C8DC".into()), 0)?;
```

## Android 使用

详见 [android/README.md](android/README.md)。要点：

```bash
cargo install cargo-ndk
./scripts/build-android.sh   # 产出 android/jniLibs/<abi>/libchange_bg_ffi.so（约 1MB/ABI）
```

- 运行时依赖 `libonnxruntime.so`（官方 [onnxruntime-android 1.22.0 AAR](https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar)，MIT；已提取到 `android/jniLibs/`，也可用 Gradle 依赖引入，版本须 ≥ 1.22.0）。
- Kotlin 封装 `com.changebg.ChangeBg`：`init(nativeLibraryDir)` 一次，然后 `nativeProcess(input, output, modelPath, "u2netp", mode, arg, feather)`。
- 模型放 assets（u2netp 仅 4.4MB）首启拷贝到 filesDir。

## C ABI（其他宿主语言 / iOS）

```c
int cbg_set_ort_path(const char* path);  // dynamic 版传 libonnxruntime 路径；static 版传 ""
int cbg_process(const char* input, const char* output, const char* model_path,
                const char* model_kind, int mode, const char* arg, unsigned feather);
const char* cbg_last_error(void);
// mode: 0=color(arg=颜色) 1=bg-image(arg=路径) 2=transparent 3=matte；返回 0 成功 / -1 失败
```

FFI 两种链接方式：`--features dynamic`（默认，Android 用，运行时加载 ORT）/ `--no-default-features --features static`（PC 嵌入，静态链接）。

## 实测性能（x86_64 macOS 12，老款 CPU 8 线程，1067×600 输入）

| 模型 | 模型加载 | 推理 | 说明 |
|---|---|---|---|
| birefnet（930MB） | 8.2s | ~25s | 复杂背景/长发细丝质量最好 |
| birefnet-lite | 4.4s | ~13s | 简单背景接近完整版，复杂背景会丢细发丝 |
| mvanet（int8） | 1.2s | ~15s | 边缘偏硬，发丝处有暗晕 |
| ormbg | 0.7s | ~2.0s | 人像最快，长发细丝有丢失 |
| rmbg-1.4 | 0.7s | ~2.0s | 质量/速度最均衡，但许可不可商用 |
| isnet-general-use | 0.8s | 1.9s | 颈部易出白斑 |
| u2net | 0.7s | 0.9s | 复杂背景灰雾 |
| u2netp | 0.1s | 0.4s | 快速预览/移动端 |

批量处理复用 `Segmenter` 可摊薄加载成本。质量优先用 birefnet（或速度更快的 rmbg-1.4），速度优先用 ormbg / u2net / u2netp。

## App 画布：vello 0.4 双后端（cherry-render）

编辑器（S6 预览 / S9 精修 / S8 背景合成）的图层不再依赖 Compose 逐帧 `drawBitmap`，改由
`crates/cherry-render` 组织成同一份场景，渲染到两条后端：

| 后端 | crate | 用途 |
|---|---|---|
| GPU | `vello_gpu = "0.4.0"` + `wgpu = "30"` | Android（Vulkan）/ 桌面 Metal、DX12 |
| CPU | `vello_cpu = "0.4.0"` | 老 GPU 兜底、桌面对照、CI 出图 |

```bash
# 桌面对照图（CPU 后端，无需显卡）
cargo run -p cherry-render --example cpu_preview -- design/assets/portrait.jpg design/assets/cut_portrait.png examples/cherry_vello_cpu.png
# GPU 离屏渲染（需可编译 vello 计算着色器的 GPU）
cargo run -p cherry-render --example offscreen
# 不同画布尺寸的 CPU 光栅化耗时
cargo run --release -p cherry-render --example bench
# 预览像素回归（S6/S8/S9 三张基准图，CPU 后端跑，无需 GPU）
cargo test -p cherry-render --test golden
# 布局/配色改动后刷新基准
CHERRY_GOLDEN_REFRESH=1 cargo test -p cherry-render --test golden
```

实测（本机 2015 款 Intel Iris Pro / macOS）：

- CPU 光栅化：1067×600 **13 ms**、2048×2048 **45 ms**、3000×4000 **133 ms**；
- 该机 Metal 编译器对 vello 的 image/blur 计算着色器报 `Compiler attempted an internal error`，
  `full_image_support` 打不开；因此桌面对照走 CPU，GPU 路径以 `aarch64-linux-android` 编译通过 +
  真机（Adreno/Mali Vulkan）验证，见 `android/README.md`。

其他要点：

- `vello_gpu 0.4` 与旧版差异：`Renderer::new(device, queue, config)`、`render(..., RenderOptions)`，
  `Scene` 改成 `set_paint(...)` + `fill_path/fill_rect` 状态式绘制；
- 需要 `full_image_support` 才能做图片采样；`blurred_rounded_rect`/`gradient_sweep` 等可按需裁剪包体；
- **`ImageSource::Pixmap` 只支持 CPU 后端**：vello_gpu 传 pixmap 会 panic
  `pixmap image sources are not supported by Vello GPU`，GPU 侧必须
  `ImageSource::external_texture(TextureId(id), TextureRegion::Full, may_have_transparency)`
  并在 render 时往 `TextureBindings` 里塞对应 `wgpu::TextureView`。

### Android 接入：JNI 离屏渲染 + 读回

`crates/cherry-render/src/android.rs` 把同一份场景接到 App：

| JNI | 作用 |
|---|---|
| `nativeInit(w,h)` | 建 Vulkan(WGPU) device + `Renderer`（Rgba8UnormSrgb 离屏目标） |
| `nativeSetImages(photo, cut)` | 上传两张图为纹理（`queue.write_texture`），持有 `TextureBindings` 引用 |
| `nativeRenderBytes(frac)` | 渲染一帧 → 读回 RGBA 字节（行已去 256 对齐 padding） |
| `nativeUpdateCut(px,w,h)` | S9 精修换笔后只重传抠图纹理 |
| `nativeRenderRefineBytes(cx,cy,r,erase)` | S9 精修一帧：棋盘格 + 抠图 + 画笔圆环（`fill_ring` 用反向内圆挖空） |
| `nativeRenderBgBytes(argb,useImage,bright)` | S8 换背景预览：纯色底 / 图片 cover + 亮度，再叠抠图 |
| `nativeResize(w,h)` / `nativeRelease()` | 重建目标 / 释放 |

Kotlin 侧 `com.changebg.render.VelloPreview` 把字节转 `Bitmap` 交给 Compose `Image`，失败自动回落到
原来的 Compose `Canvas` 绘制（`onFail → gpuOk=false`）。

为什么不用 SurfaceView/TextureView 直接上屏：两种容器都试过，`nativeRender` 每帧成功返回、
无 wgpu validation 错误、无 panic，但画面上永远看不到内容（连"整屏纯粉"调试帧也不可见），
SurfaceView 只给出黑底（`setZOrderMediaOverlay` 也一样）。定位是帧没有进入窗口合成，排查成本高；
编辑器只在拖动/换底时重绘，离屏渲染 + 回读更稳，也顺带保住了 Compose 的圆角裁剪与徽标叠层。

Kotlin 侧用 `Channel.CONFLATED` 收敛重绘请求（拖动时只画最新一帧，抬手一定补画最后一帧），
笔刷仍直接改 `Bitmap`，改完再重传纹理，保证屏幕与导出像素一致。

真机实测（OPPO PFJM10 / Adreno 642L / Vulkan，996×1327 画布）：编辑器每帧 **10–14 ms**、精修每帧
**5–9 ms**（含 readback + 纹理重传），拖动分割线与画笔都跟手；首次 init + 上传两张 1067×600 纹理约 40 ms。

渲染耗时埋点：Rust 侧 `LAST_MICROS` 记录每帧（含 readback）耗时，`nativeLastRenderMs()` 暴露给 Kotlin，
设置页「GPU 画布」卡片显示最近一帧毫秒数与累计帧数（真机 996×1327 编辑页实测 11–14 ms）。

S9 精修的「撤销 / 重做 / 重置全部」用 8 步位图快照实现（每笔落笔前存一份 1067×600 ARGB，
约 2.5MB/份），撤销后 `working` 换新 Bitmap，vello 画布随之重建并重传纹理，屏幕与导出保持一致。

S8 换背景预览也走这套画布：纯色底 / 背景图（cover 裁切 + 亮度白纱）→ 抠图。模糊滑杆在预览里用
「先降采样再放大」近似（`factor = 1/(1+9*blur)`），导出仍走 `compositeOnImage` 的真实高斯；这样滑杆
拖动时每帧只有一次纹理上传 + 一次 10 ms 渲染。

## 许可

- 代码：MIT OR Apache-2.0。
- 模型权重：Apache-2.0（U2Net / U2Netp / ISNet），可商用。
- ONNX Runtime：MIT。