//! Android JNI：vello_cpu 光栅化 S6/S8/S9 预览，输出 RGBA 交给 Compose。
//!
//! 相比原先的 vello_gpu + wgpu：不再建 Vulkan 设备/纹理、不用 SurfaceView 上屏，
//! 也没有 GPU 读回，直接写一块复用的输出缓冲；`RenderContext` / `Resources` / 缓冲
//! 三个对象跨帧复用，只有尺寸变化才重建。

use std::sync::Mutex;
use std::time::Instant;

use jni::objects::{JByteArray, JClass};
use jni::sys::{jboolean, jfloat, jint};
use jni::JNIEnv;

use vello_cpu::{PixmapMut, RenderContext, Resources};

use crate::{build_bg_fit, build_editor_fit, build_refine_fit, pixmap_from_rgba, ImageHandle, Theme};

/// 设备密度兜底：1.0 = mdpi，异常输入夹到 0.5..=4.0
fn sanitize_density(ui: jfloat) -> f64 {
    (ui as f64).clamp(0.5, 4.0)
}

const TAG: &str = "CherryRender";

struct CpuCanvas {
    ctx: RenderContext,
    resources: Resources,
    width: u32,
    height: u32,
    /// 输出缓冲（RGBA8，跨帧复用，避免每帧分配 5MB）
    buf: Vec<u8>,
    /// 设备密度（dp → px）：分割线、把手、画笔环按它缩放，保证不同 dpi 下视觉一致
    ui: f64,
    /// 当前主题色（App 切主题时同步，画布与 Compose 保持一致）
    theme: Theme,
}

struct Assets {
    photo: ImageHandle,
    cut: ImageHandle,
}

static CANVAS: Mutex<Option<CpuCanvas>> = Mutex::new(None);
static ASSETS: Mutex<Option<Assets>> = Mutex::new(None);
/// 最近一帧总耗时（微秒），给 App 侧性能埋点
static LAST_MICROS: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

fn from_byte_array(env: &mut JNIEnv, arr: &JByteArray) -> Option<Vec<u8>> {
    let len = env.get_array_length(arr).ok()? as usize;
    let mut buf = vec![0i8; len];
    env.get_byte_array_region(arr, 0, &mut buf).ok()?;
    Some(buf.iter().map(|b| *b as u8).collect())
}

fn new_canvas(width: u32, height: u32, ui: f64) -> CpuCanvas {
    CpuCanvas {
        ctx: RenderContext::new(width as u16, height as u16),
        resources: Resources::new(),
        width,
        height,
        buf: vec![0u8; width as usize * height as usize * 4],
        ui,
        theme: Theme::default(),
    }
}

/// 画一帧到 canvas.buf，返回三段耗时（场景 / 光栅 / 合计）毫秒
fn render_canvas(
    canvas: &mut CpuCanvas,
    build: impl FnOnce(&mut RenderContext, f64, f64),
) -> (f64, f64) {
    let CpuCanvas { ctx, resources, width, height, buf, .. } = canvas;
    let started = Instant::now();

    ctx.reset();
    build(ctx, *width as f64, *height as f64);
    ctx.flush();
    let scene_ms = started.elapsed().as_secs_f64() * 1000.0;

    let raster_start = Instant::now();
    let target = PixmapMut::new(*width as u16, *height as u16, buf).expect("输出缓冲尺寸不匹配");
    ctx.render(target, resources);
    let raster_ms = raster_start.elapsed().as_secs_f64() * 1000.0;

    let total_ms = started.elapsed().as_secs_f64() * 1000.0;
    LAST_MICROS.store((total_ms * 1000.0) as u64, std::sync::atomic::Ordering::Relaxed);
    (scene_ms, raster_ms)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeInit(
    _env: JNIEnv,
    _class: JClass,
    width: jint,
    height: jint,
    density: jfloat,
) -> jint {
    android_logger::init_once(
        android_logger::Config::default().with_max_level(log::LevelFilter::Info).with_tag(TAG),
    );
    std::panic::set_hook(Box::new(|info| log::error!("panic: {info}")));

    let (w, h) = (width.max(1) as u32, height.max(1) as u32);
    let ui = sanitize_density(density);
    *CANVAS.lock().unwrap() = Some(new_canvas(w, h, ui));
    log::info!("nativeInit ok {w}x{h} @{ui}x（vello_cpu 光栅化）");
    0
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeSetImages(
    mut env: JNIEnv,
    _class: JClass,
    photo: JByteArray,
    pw: jint,
    ph: jint,
    cut: JByteArray,
    cw: jint,
    ch: jint,
) -> jboolean {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let t = Instant::now();
        let (Some(photo_bytes), Some(cut_bytes)) = (from_byte_array(&mut env, &photo), from_byte_array(&mut env, &cut)) else {
            return Err("读取字节数组失败".to_string());
        };
        let photo = ImageHandle::new(pixmap_from_rgba(photo_bytes, pw as u32, ph as u32, false), false);
        let cut = ImageHandle::new(pixmap_from_rgba(cut_bytes, cw as u32, ch as u32, true), true);
        *ASSETS.lock().unwrap() = Some(Assets { photo, cut });
        Ok::<u128, String>(t.elapsed().as_micros())
    }));
    match result {
        Ok(Ok(micros)) => {
            log::info!("setImages ok {pw}x{ph} / {cw}x{ch}，耗时 {:.1}ms", micros as f64 / 1000.0);
            jni::sys::JNI_TRUE
        }
        Ok(Err(e)) => {
            log::error!("setImages 失败: {e}");
            jni::sys::JNI_FALSE
        }
        Err(_) => jni::sys::JNI_FALSE,
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeUpdateCut(
    mut env: JNIEnv,
    _class: JClass,
    cut: JByteArray,
    cw: jint,
    ch: jint,
) -> jboolean {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let t = Instant::now();
        let cut_bytes = from_byte_array(&mut env, &cut).ok_or("读取字节数组失败")?;
        let handle = ImageHandle::new(pixmap_from_rgba(cut_bytes, cw as u32, ch as u32, true), true);
        let mut guard = ASSETS.lock().unwrap();
        let assets = guard.as_mut().ok_or("尚未 setImages")?;
        assets.cut = handle;
        Ok::<u128, String>(t.elapsed().as_micros())
    }));
    match result {
        Ok(Ok(micros)) => {
            log::info!("updateCut {cw}x{ch}，耗时 {:.1}ms", micros as f64 / 1000.0);
            jni::sys::JNI_TRUE
        }
        Ok(Err(e)) => {
            log::error!("updateCut 失败: {e}");
            jni::sys::JNI_FALSE
        }
        Err(_) => jni::sys::JNI_FALSE,
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeResize(
    _env: JNIEnv,
    _class: JClass,
    width: jint,
    height: jint,
) -> jboolean {
    let (w, h) = (width.max(1) as u32, height.max(1) as u32);
    let (ui, theme) = CANVAS.lock().unwrap().as_ref().map(|c| (c.ui, c.theme)).unwrap_or((1.0, Theme::default()));
    let mut canvas = new_canvas(w, h, ui);
    canvas.theme = theme;
    *CANVAS.lock().unwrap() = Some(canvas);
    log::info!("nativeResize -> {w}x{h}");
    jni::sys::JNI_TRUE
}

/// App 主题切换时同步画布颜色（ARGB）：把手/分割线强调色 + 棋盘格两色。
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeSetTheme(
    _env: JNIEnv,
    _class: JClass,
    pink: jint,
    pink_deep: jint,
    checker_light: jint,
    checker_dark: jint,
) {
    if let Some(canvas) = CANVAS.lock().unwrap().as_mut() {
        canvas.theme = Theme {
            pink: pink as u32,
            pink_deep: pink_deep as u32,
            checker_light: checker_light as u32,
            checker_dark: checker_dark as u32,
            ink: canvas.theme.ink,
        };
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRelease(_env: JNIEnv, _class: JClass) {
    *CANVAS.lock().unwrap() = None;
    *ASSETS.lock().unwrap() = None;
}

fn render_to_array<'a>(
    env: &mut JNIEnv<'a>,
    kind: &str,
    build: impl FnOnce(&mut RenderContext, f64, f64, f64, Theme),
) -> JByteArray<'a> {
    let mut guard = CANVAS.lock().unwrap();
    let Some(canvas) = guard.as_mut() else { return JByteArray::default() };
    let assets = ASSETS.lock().unwrap();
    let Some(_assets) = assets.as_ref() else { return JByteArray::default() };

    let (w, h) = (canvas.width, canvas.height);
    let ui = canvas.ui;
    let theme = canvas.theme;
    let (scene_ms, raster_ms) = render_canvas(canvas, |ctx, tw, th| build(ctx, tw, th, ui, theme));
    log::info!(
        "{kind} {w}x{h}：场景 {scene_ms:.1}ms + 光栅 {raster_ms:.1}ms = {:.1}ms",
        scene_ms + raster_ms
    );
    env.byte_array_from_slice(&canvas.buf).unwrap_or_default()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRenderBytes<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    frac: jfloat,
) -> JByteArray<'a> {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> Result<JByteArray, String> {
        let assets = ASSETS.lock().unwrap();
        let (photo, cut) = assets.as_ref().map(|a| (a.photo.clone(), a.cut.clone())).ok_or("尚未 setImages")?;
        drop(assets);
        Ok(render_to_array(&mut env, "editor", |ctx, tw, th, ui, theme| {
            build_editor_fit(ctx, &photo, &cut, frac as f64, tw, th, &theme, ui);
        }))
    }));
    match result {
        Ok(Ok(array)) => array,
        Ok(Err(e)) => { log::error!("editor 渲染失败: {e}"); JByteArray::default() }
        Err(_) => JByteArray::default(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRenderRefineBytes<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    cx: jfloat,
    cy: jfloat,
    radius: jfloat,
    erase: jboolean,
) -> JByteArray<'a> {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> Result<JByteArray, String> {
        let assets = ASSETS.lock().unwrap();
        let cut = assets.as_ref().map(|a| a.cut.clone()).ok_or("尚未 setImages")?;
        drop(assets);
        let cursor = if radius > 0.5 { Some((cx as f64, cy as f64, radius as f64)) } else { None };
        Ok(render_to_array(&mut env, "refine", |ctx, tw, th, ui, theme| {
            build_refine_fit(ctx, &cut, cursor, erase != 0, tw, th, &theme, ui);
        }))
    }));
    match result {
        Ok(Ok(array)) => array,
        Ok(Err(e)) => { log::error!("refine 渲染失败: {e}"); JByteArray::default() }
        Err(_) => JByteArray::default(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRenderBgBytes<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    argb: jint,
    use_image: jboolean,
    bright: jfloat,
) -> JByteArray<'a> {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> Result<JByteArray, String> {
        let assets = ASSETS.lock().unwrap();
        let (photo, cut) = assets.as_ref().map(|a| (a.photo.clone(), a.cut.clone())).ok_or("尚未 setImages")?;
        drop(assets);
        Ok(render_to_array(&mut env, "bg", |ctx, tw, th, _ui, _theme| {
            let bg = if use_image != 0 { Some((&photo, bright as f64)) } else { None };
            build_bg_fit(ctx, &cut, bg, argb as u32, tw, th);
        }))
    }));
    match result {
        Ok(Ok(array)) => array,
        Ok(Err(e)) => { log::error!("bg 渲染失败: {e}"); JByteArray::default() }
        Err(_) => JByteArray::default(),
    }
}

/// 最近一帧渲染耗时（毫秒，含场景构建 + 光栅化）
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeLastRenderMs(_env: JNIEnv, _class: JClass) -> jfloat {
    LAST_MICROS.load(std::sync::atomic::Ordering::Relaxed) as f32 / 1000.0
}
