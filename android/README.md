# Android 接入指南

## 产物与依赖

| 文件 | 来源 | 说明 |
|---|---|---|
| `jniLibs/<abi>/libchange_bg_ffi.so` | `scripts/build-android.sh` | 本仓库 Rust 算法库（JNI + C ABI） |
| `jniLibs/<abi>/libonnxruntime.so` | [onnxruntime-android 1.22.0 AAR](https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar) | ONNX Runtime 官方 Android 库（MIT） |
| `ChangeBg.kt` | 本目录 | Kotlin 封装，包名 `com.changebg` |
| `u2netp.onnx`（推荐）/ `u2net.onnx` | hf-mirror / GitHub（见根 README） | Apache-2.0，可商用 |

支持 ABI：`arm64-v8a`、`armeabi-v7a`、`x86_64`（模拟器）。

## 构建 native 库

```bash
# 需要：Android NDK（自动取 $ANDROID_HOME/ndk 最新版）、cargo-ndk
cargo install cargo-ndk
./scripts/build-android.sh
```

`libonnxruntime.so` 已提取到 `android/jniLibs/`（该目录不入 git，换机后从 AAR 重新提取）：

```bash
curl -L -o ort.aar https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar
unzip -o ort.aar 'jni/*' -d aar_tmp
for abi in arm64-v8a armeabi-v7a x86_64; do
  mkdir -p android/jniLibs/$abi
  cp aar_tmp/jni/$abi/libonnxruntime.so android/jniLibs/$abi/
done
```

> 也可以不手动提取，直接在 Gradle 里加依赖 `implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")`，AAR 会自动带入 `libonnxruntime.so`；此时 jniLibs 里只放 `libchange_bg_ffi.so` 即可。版本必须 ≥ 1.22.0（与 ort 绑定的 C API 版本匹配）。

## Gradle 配置

```kotlin
android {
    sourceSets["main"].jniLibs.srcDirs("path/to/change-bg/android/jniLibs")
}
```

把 `ChangeBg.kt` 拷入你的源码树（保持包名 `com.changebg`，JNI 符号与之绑定）。

## 调用示例

```kotlin
// 1. 初始化（Application.onCreate 或首次使用前，一次即可）
ChangeBg.init(applicationInfo.nativeLibraryDir)

// 2. 准备模型：assets/u2netp.onnx -> filesDir（首次启动拷贝）
val model = File(filesDir, "u2netp.onnx")
if (!model.exists()) assets.open("u2netp.onnx").use { input ->
    model.outputStream().use { input.copyTo(it) }
}

// 3. 处理（建议在 Dispatchers.IO / 工作线程调用）
ChangeBg.nativeProcess(
    input = photo.absolutePath,
    output = File(filesDir, "out.png").absolutePath,
    modelPath = model.absolutePath,
    modelKind = "u2netp",
    mode = ChangeBg.MODE_COLOR,   // 0 纯色 / 1 图片背景 / 2 透明底 / 3 蒙版
    arg = "#F8C8DC",
    feather = 1,
)
```

失败会抛 `RuntimeException`，message 含具体原因。

## 性能与选型建议

- 移动端默认 **u2netp**（4.4MB，320×320 输入）：中端手机 CPU 单张约 1s 内；APK 增量小。
- 质量优先用 **u2net**（168MB）或 **isnet-general-use**（170MB，1024 输入）：建议按需下载模型而非打进 APK。
- 线程数自动取 `min(可用核数, 8)`；批量处理时同一进程内模型会话可复用（FFI 当前每次调用加载模型，高频场景可扩展常驻会话接口）。