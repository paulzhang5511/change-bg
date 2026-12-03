package com.changebg

/**
 * change-bg Android 封装。
 *
 * 依赖两个 native 库（放入 jniLibs/<abi>/）：
 *  - libonnxruntime.so  （ONNX Runtime 1.22.0，来自官方 onnxruntime-android AAR）
 *  - libchange_bg_ffi.so（本仓库 scripts/build-android.sh 产出）
 *
 * 模型文件（如 u2netp.onnx）需随 assets 打包并在首次启动时拷贝到 filesDir，
 * 然后把绝对路径传给 nativeProcess。
 */
object ChangeBg {
    const val MODE_COLOR = 0       // arg = "#RRGGBB" 或 white/black/red/green/blue/pink
    const val MODE_BG_IMAGE = 1    // arg = 背景图片绝对路径
    const val MODE_TRANSPARENT = 2 // arg 忽略，输出透明底 PNG
    const val MODE_MATTE = 3       // arg 忽略，输出灰度蒙版

    init {
        System.loadLibrary("onnxruntime")
        System.loadLibrary("change_bg_ffi")
    }

    /** 用 context.applicationInfo.nativeLibraryDir 初始化 ONNX Runtime。 */
    fun init(nativeLibDir: String): Boolean =
        nativeInit("$nativeLibDir/libonnxruntime.so")

    /**
     * 处理图片。失败抛 RuntimeException。
     * @param modelKind "isnet-general-use" / "u2net" / "u2netp"
     */
    @JvmStatic
    external fun nativeProcess(
        input: String,
        output: String,
        modelPath: String,
        modelKind: String,
        mode: Int,
        arg: String?,
        feather: Int,
    ): Boolean

    @JvmStatic
    private external fun nativeInit(ortLibPath: String): Boolean
}