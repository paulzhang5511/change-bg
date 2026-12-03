//! change-bg-ffi：把核心算法暴露为 C ABI 与 JNI，供 Android / PC 宿主调用。
//!
//! 运行时依赖：本 crate 以 `load-dynamic` 方式链接 ONNX Runtime，
//! 宿主需先提供 `libonnxruntime`（Android: System.loadLibrary("onnxruntime")，
//! 并通过 `nativeInit` / `cbg_set_ort_path` 传入其完整路径）。
//!
//! JNI 类名固定为 `com.changebg.ChangeBg`（见 android/ChangeBg.kt）。

use std::cell::RefCell;
use std::ffi::{CStr, CString, c_char};
use std::os::raw::{c_int, c_uint};
use std::path::PathBuf;

use change_bg_core::{ModelKind, OutputMode, ProcessOptions, process};

// ---------------------------------------------------------------------------
// 公共实现
// ---------------------------------------------------------------------------

fn set_ort_path(path: &str) -> Result<(), String> {
    // ort 在 dlopen 失败时会 panic，这里兜住转成错误返回。
    // 静态链接（feature = "static"）时传空串即可，忽略路径。
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        #[cfg(feature = "dynamic")]
        if !path.is_empty() {
            unsafe { std::env::set_var("ORT_DYLIB_PATH", path) };
            return ort::init_from(path).with_name("change-bg").commit();
        }
        let _ = path;
        ort::init().with_name("change-bg").commit()
    }));
    match result {
        Ok(Ok(_)) => Ok(()),
        Ok(Err(e)) => Err(format!("ONNX Runtime 初始化失败: {e}")),
        Err(payload) => {
            let detail = payload
                .downcast_ref::<String>()
                .cloned()
                .or_else(|| payload.downcast_ref::<&str>().map(|s| s.to_string()))
                .unwrap_or_else(|| "<no panic message>".into());
            Err(format!("ONNX Runtime 加载失败：{detail}（请检查库路径、ABI 与系统版本兼容性）"))
        }
    }
}

fn run(
    input: &str,
    output: &str,
    model_path: &str,
    model_kind: &str,
    mode: i32,
    arg: Option<&str>,
    feather: u32,
) -> Result<(), String> {
    let map_err = |e: anyhow::Error| format!("{e:#}");
    let kind = ModelKind::parse(model_kind).map_err(map_err)?;
    let mode = match mode {
        0 => OutputMode::Color(arg.ok_or("mode=0(color) 需要 arg 颜色参数")?.to_string()),
        1 => OutputMode::BgImage(PathBuf::from(arg.ok_or("mode=1(bg-image) 需要 arg 路径参数")?)),
        2 => OutputMode::Transparent,
        3 => OutputMode::Matte,
        _ => return Err(format!("未知 mode: {mode}（0=color 1=bg-image 2=transparent 3=matte）")),
    };
    let opts = ProcessOptions {
        model_path: PathBuf::from(model_path),
        kind,
        mode,
        feather,
        defringe: true,
    };
    process(
        std::path::Path::new(input),
        std::path::Path::new(output),
        &opts,
    )
    .map(|_| ())
    .map_err(map_err)
}

// ---------------------------------------------------------------------------
// C ABI（PC 嵌入 / iOS / 其他语言绑定）
// ---------------------------------------------------------------------------

thread_local! {
    static LAST_ERROR: RefCell<CString> = RefCell::new(CString::default());
}

fn stash_error(msg: String) {
    LAST_ERROR.with(|e| {
        *e.borrow_mut() = CString::new(msg).unwrap_or_else(|_| CString::new("error").unwrap());
    });
}

/// 返回最近一次错误的描述；无错误时为空串。指针在下一次本线程调用前有效。
#[unsafe(no_mangle)]
pub extern "C" fn cbg_last_error() -> *const c_char {
    LAST_ERROR.with(|e| e.borrow().as_ptr())
}

unsafe fn cstr<'a>(p: *const c_char, name: &str) -> Result<&'a str, String> {
    if p.is_null() {
        return Err(format!("参数 {name} 为空指针"));
    }
    unsafe { CStr::from_ptr(p) }
        .to_str()
        .map_err(|_| format!("参数 {name} 不是合法 UTF-8"))
}

/// 设置 libonnxruntime 完整路径并初始化。返回 0 成功，-1 失败（见 cbg_last_error）。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn cbg_set_ort_path(path: *const c_char) -> c_int {
    match unsafe { cstr(path, "path") }.and_then(set_ort_path) {
        Ok(()) => 0,
        Err(e) => {
            stash_error(e);
            -1
        }
    }
}

/// 处理图片。mode: 0=color(arg=颜色) 1=bg-image(arg=路径) 2=transparent 3=matte。
/// 返回 0 成功，-1 失败（见 cbg_last_error）。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn cbg_process(
    input: *const c_char,
    output: *const c_char,
    model_path: *const c_char,
    model_kind: *const c_char,
    mode: c_int,
    arg: *const c_char,
    feather: c_uint,
) -> c_int {
    let result = (|| {
        let input = unsafe { cstr(input, "input") }?;
        let output = unsafe { cstr(output, "output") }?;
        let model_path = unsafe { cstr(model_path, "model_path") }?;
        let model_kind = unsafe { cstr(model_kind, "model_kind") }?;
        let arg = if arg.is_null() {
            None
        } else {
            Some(unsafe { cstr(arg, "arg") }?)
        };
        run(input, output, model_path, model_kind, mode, arg, feather)
    })();
    match result {
        Ok(()) => 0,
        Err(e) => {
            stash_error(e);
            -1
        }
    }
}

// ---------------------------------------------------------------------------
// JNI（Android，类 com.changebg.ChangeBg，方法均为 @JvmStatic）
// ---------------------------------------------------------------------------

use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, JNI_FALSE, JNI_TRUE};

fn jstr(env: &mut JNIEnv, s: &JString) -> Result<String, String> {
    env.get_string(s)
        .map(|v| v.into())
        .map_err(|e| format!("读取字符串参数失败: {e}"))
}

fn throw(env: &mut JNIEnv, msg: &str) -> jboolean {
    let _ = env.throw_new("java/lang/RuntimeException", msg);
    JNI_FALSE
}

/// nativeInit(ortLibPath: String): Boolean
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_ChangeBg_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    ort_lib_path: JString,
) -> jboolean {
    match jstr(&mut env, &ort_lib_path).and_then(|p| set_ort_path(&p)) {
        Ok(()) => JNI_TRUE,
        Err(e) => throw(&mut env, &e),
    }
}

/// nativeProcess(input, output, modelPath, modelKind, mode, arg, feather): Boolean
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_ChangeBg_nativeProcess(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
    output: JString,
    model_path: JString,
    model_kind: JString,
    mode: jint,
    arg: JString,
    feather: jint,
) -> jboolean {
    let result = (|| {
        let input = jstr(&mut env, &input)?;
        let output = jstr(&mut env, &output)?;
        let model_path = jstr(&mut env, &model_path)?;
        let model_kind = jstr(&mut env, &model_kind)?;
        let arg = if arg.is_null() {
            None
        } else {
            Some(jstr(&mut env, &arg)?)
        };
        run(
            &input,
            &output,
            &model_path,
            &model_kind,
            mode,
            arg.as_deref(),
            feather.max(0) as u32,
        )
    })();
    match result {
        Ok(()) => JNI_TRUE,
        Err(e) => throw(&mut env, &e),
    }
}