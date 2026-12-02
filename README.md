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

## 许可

- 代码：MIT OR Apache-2.0。
- 模型权重：Apache-2.0（U2Net / U2Netp / ISNet），可商用。
- ONNX Runtime：MIT。