//! Android JNI：vello_gpu 离屏渲染到 RGBA8 纹理，读回像素交给 Compose 显示。
//!
//! 之所以不走 SurfaceView/SurfaceTexture：Compose 里 TextureView/SurfaceView 与窗口合成
//! 语义复杂（层级、圆角裁剪、透明通道都容易出问题），而编辑器只在拖动/换底时重绘，
//! 一次读回 ~5MB 在真机上 1–3ms，足够用，还避免了 Surface 生命周期问题。
//!
//! Kotlin：`VelloNative.nativeInit(w,h)` → `nativeRenderBytes(frac)` → RGBA 字节。

use std::sync::Mutex;

use jni::objects::{JByteArray, JClass};
use jni::sys::{jboolean, jfloat, jint};
use jni::JNIEnv;

use vello_gpu::{RenderOptions, RenderTarget, RenderTargetConfig, Renderer, Scene, TextureBindings};

use crate::{build_bg_fit, build_editor_fit, build_refine_fit, ImageHandle, Theme};

struct GpuCanvas {
    device: wgpu::Device,
    queue: wgpu::Queue,
    format: wgpu::TextureFormat,
    width: u32,
    height: u32,
    renderer: Renderer,
    resources: vello_gpu::Resources,
}

struct Assets {
    photo: ImageHandle,
    cut: ImageHandle,
    views: Vec<wgpu::TextureView>,
}

static CANVAS: Mutex<Option<GpuCanvas>> = Mutex::new(None);
/// 最近一帧渲染耗时（微秒），给 App 侧做性能埋点
static LAST_MICROS: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);
static ASSETS: Mutex<Option<Assets>> = Mutex::new(None);

fn from_byte_array(env: &mut JNIEnv, arr: &JByteArray) -> Option<Vec<u8>> {
    let len = env.get_array_length(arr).ok()? as usize;
    let mut buf = vec![0i8; len];
    env.get_byte_array_region(arr, 0, &mut buf).ok()?;
    Some(buf.iter().map(|b| *b as u8).collect())
}

fn create_canvas(width: u32, height: u32) -> Result<GpuCanvas, String> {
    let instance = wgpu::Instance::new(wgpu::InstanceDescriptor {
        backends: wgpu::Backends::VULKAN,
        ..wgpu::InstanceDescriptor::new_without_display_handle()
    });
    let adapter = pollster::block_on(instance.request_adapter(&wgpu::RequestAdapterOptions {
        power_preference: wgpu::PowerPreference::HighPerformance,
        ..Default::default()
    }))
    .map_err(|e| format!("无可用 adapter: {e:?}"))?;
    let info = adapter.get_info();
    log::info!("adapter: {} {:?}", info.name, info.backend);

    let (device, queue) = pollster::block_on(adapter.request_device(&wgpu::DeviceDescriptor::default()))
        .map_err(|e| format!("request_device 失败: {e:?}"))?;

    let format = wgpu::TextureFormat::Rgba8UnormSrgb;
    let (renderer, resources) = Renderer::new(
        &device,
        &queue,
        &RenderTargetConfig { format, width: width as u16, height: height as u16 },
    );
    Ok(GpuCanvas { device, queue, format, width, height, renderer, resources })
}

fn upload_texture(
    device: &wgpu::Device,
    queue: &wgpu::Queue,
    bytes: &[u8],
    w: u32,
    h: u32,
    id: u32,
    transparent: bool,
) -> Result<(ImageHandle, wgpu::TextureView), String> {
    if bytes.len() < (w * h * 4) as usize {
        return Err(format!("像素数据不足 {} < {}", bytes.len(), w * h * 4));
    }
    let texture = device.create_texture(&wgpu::TextureDescriptor {
        label: Some("cherry-image"),
        size: wgpu::Extent3d { width: w, height: h, depth_or_array_layers: 1 },
        mip_level_count: 1,
        sample_count: 1,
        dimension: wgpu::TextureDimension::D2,
        format: wgpu::TextureFormat::Rgba8UnormSrgb,
        usage: wgpu::TextureUsages::TEXTURE_BINDING | wgpu::TextureUsages::COPY_DST,
        view_formats: &[],
    });
    queue.write_texture(
        wgpu::TexelCopyTextureInfo {
            texture: &texture,
            mip_level: 0,
            origin: wgpu::Origin3d::ZERO,
            aspect: wgpu::TextureAspect::All,
        },
        bytes,
        wgpu::TexelCopyBufferLayout {
            offset: 0,
            bytes_per_row: Some(w * 4),
            rows_per_image: Some(h),
        },
        wgpu::Extent3d { width: w, height: h, depth_or_array_layers: 1 },
    );
    Ok((ImageHandle::Texture { id, width: w, height: h, transparent }, texture.create_view(&wgpu::TextureViewDescriptor::default())))
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeInit(
    _env: JNIEnv,
    _class: JClass,
    width: jint,
    height: jint,
) -> jint {
    android_logger::init_once(
        android_logger::Config::default().with_max_level(log::LevelFilter::Info).with_tag("CherryVello"),
    );
    std::panic::set_hook(Box::new(|info| log::error!("panic: {info}")));

    match create_canvas(width.max(1) as u32, height.max(1) as u32) {
        Ok(c) => {
            log::info!("nativeInit ok {}x{}", width, height);
            *CANVAS.lock().unwrap() = Some(c);
            0
        }
        Err(e) => {
            log::error!("nativeInit 失败: {e}");
            -1
        }
    }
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
        let (Some(photo_bytes), Some(cut_bytes)) = (from_byte_array(&mut env, &photo), from_byte_array(&mut env, &cut)) else {
            return Err("读取字节数组失败".to_string());
        };
        let mut guard = CANVAS.lock().unwrap();
        let Some(canvas) = guard.as_mut() else {
            return Err("尚未 init".to_string());
        };
        let (photo, photo_view) =
            upload_texture(&canvas.device, &canvas.queue, &photo_bytes, pw as u32, ph as u32, 1, false)?;
        let (cut, cut_view) =
            upload_texture(&canvas.device, &canvas.queue, &cut_bytes, cw as u32, ch as u32, 2, true)?;
        *ASSETS.lock().unwrap() = Some(Assets { photo, cut, views: vec![photo_view, cut_view] });
        Ok(())
    }));
    match result {
        Ok(Ok(())) => {
            log::info!("setImages ok {pw}x{ph} / {cw}x{ch}");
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
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeResize(
    _env: JNIEnv,
    _class: JClass,
    width: jint,
    height: jint,
) -> jboolean {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let canvas = create_canvas(width.max(1) as u32, height.max(1) as u32)?;
        *CANVAS.lock().unwrap() = Some(canvas);
        Ok::<(), String>(())
    }));
    matches!(result, Ok(Ok(()))).then_some(jni::sys::JNI_TRUE).unwrap_or(jni::sys::JNI_FALSE)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRelease(_env: JNIEnv, _class: JClass) {
    *CANVAS.lock().unwrap() = None;
    *ASSETS.lock().unwrap() = None;
}

/// 渲染一帧并返回 RGBA 字节（行已去 padding），失败返回 null
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRenderBytes<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    frac: jfloat,
) -> JByteArray<'a> {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| render_pixels(frac)));
    match result {
        Ok(Ok(bytes)) => match env.byte_array_from_slice(&bytes) {
            Ok(arr) => arr,
            Err(e) => {
                log::error!("返回字节数组失败: {e}");
                JByteArray::default()
            }
        },
        Ok(Err(e)) => {
            log::error!("render 失败: {e}");
            JByteArray::default()
        }
        Err(_) => JByteArray::default(),
    }
}

fn render_pixels(frac: f32) -> Result<Vec<u8>, String> {
    let started = std::time::Instant::now();
    let mut guard = CANVAS.lock().unwrap();
    let canvas = guard.as_mut().ok_or("尚未 init")?;
    let assets_guard = ASSETS.lock().unwrap();
    let assets = assets_guard.as_ref().ok_or("尚未 setImages")?;
    let (width, height, format) = (canvas.width, canvas.height, canvas.format);
    let pixels = render_canvas(canvas, assets, width, height, format, |scene, w, h| {
        build_editor_fit(scene, &assets.photo, &assets.cut, frac as f64, w, h, &Theme::default());
    })?;
    log::info!("render {}x{} frac={frac:.2} 用时 {:.1}ms", width, height, started.elapsed().as_secs_f64() * 1000.0);
    Ok(pixels)
}

fn render_canvas(
    canvas: &mut GpuCanvas,
    assets: &Assets,
    width: u32,
    height: u32,
    format: wgpu::TextureFormat,
    build: impl FnOnce(&mut Scene, f64, f64),
) -> Result<Vec<u8>, String> {
    let started = std::time::Instant::now();
    let texture = canvas.device.create_texture(&wgpu::TextureDescriptor {
        label: Some("cherry-target"),
        size: wgpu::Extent3d { width, height, depth_or_array_layers: 1 },
        mip_level_count: 1,
        sample_count: 1,
        dimension: wgpu::TextureDimension::D2,
        format,
        usage: wgpu::TextureUsages::RENDER_ATTACHMENT | wgpu::TextureUsages::COPY_SRC,
        view_formats: &[],
    });
    let view = texture.create_view(&wgpu::TextureViewDescriptor::default());

    let mut scene = Scene::new(width as u16, height as u16);
    build(&mut scene, width as f64, height as f64);

    let mut encoder = canvas.device.create_command_encoder(&wgpu::CommandEncoderDescriptor { label: Some("cherry") });
    let mut bindings = TextureBindings::new();
    bindings.insert(vello_gpu::TextureId(1), assets.views[0].clone());
    bindings.insert(vello_gpu::TextureId(2), assets.views[1].clone());
    canvas
        .renderer
        .render(&scene, &mut canvas.resources, &mut encoder, RenderTarget { view: &view, depth_view: None }, &bindings, RenderOptions::default())
        .map_err(|e| format!("vello {e:?}"))?;

    let unpadded = width * 4;
    let padded = unpadded.div_ceil(256) * 256;
    let buffer = canvas.device.create_buffer(&wgpu::BufferDescriptor {
        label: Some("cherry-readback"),
        size: (padded * height) as u64,
        usage: wgpu::BufferUsages::COPY_DST | wgpu::BufferUsages::MAP_READ,
        mapped_at_creation: false,
    });
    encoder.copy_texture_to_buffer(
        wgpu::TexelCopyTextureInfo { texture: &texture, mip_level: 0, origin: wgpu::Origin3d::ZERO, aspect: wgpu::TextureAspect::All },
        wgpu::TexelCopyBufferInfo {
            buffer: &buffer,
            layout: wgpu::TexelCopyBufferLayout { offset: 0, bytes_per_row: Some(padded), rows_per_image: Some(height) },
        },
        wgpu::Extent3d { width, height, depth_or_array_layers: 1 },
    );
    canvas.queue.submit([encoder.finish()]);

    let slice = buffer.slice(..);
    let (tx, rx) = std::sync::mpsc::channel();
    slice.map_async(wgpu::MapMode::Read, move |r| {
        let _ = tx.send(r);
    });
    canvas
        .device
        .poll(wgpu::PollType::Wait { submission_index: None, timeout: None })
        .map_err(|e| format!("poll {e:?}"))?;
    rx.recv().map_err(|e| e.to_string())?.map_err(|e| format!("map {e:?}"))?;

    let mapped = slice.get_mapped_range().map_err(|e| format!("range {e:?}"))?;
    let mut rgba = Vec::with_capacity((unpadded * height) as usize);
    for row in 0..height {
        let start = (row * padded) as usize;
        rgba.extend_from_slice(&mapped[start..start + unpadded as usize]);
    }
    drop(mapped);
    buffer.unmap();
    LAST_MICROS.store(started.elapsed().as_micros() as u64, std::sync::atomic::Ordering::Relaxed);
    Ok(rgba)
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
        let cut_bytes = from_byte_array(&mut env, &cut).ok_or("读取字节数组失败")?;
        let mut guard = CANVAS.lock().unwrap();
        let canvas = guard.as_mut().ok_or("尚未 init")?;
        let (handle, view) =
            upload_texture(&canvas.device, &canvas.queue, &cut_bytes, cw as u32, ch as u32, 2, true)?;
        let mut assets_guard = ASSETS.lock().unwrap();
        let assets = assets_guard.as_mut().ok_or("尚未 setImages")?;
        assets.cut = handle;
        assets.views[1] = view;
        Ok::<(), String>(())
    }));
    match result {
        Ok(Ok(())) => jni::sys::JNI_TRUE,
        Ok(Err(e)) => {
            log::error!("updateCut 失败: {e}");
            jni::sys::JNI_FALSE
        }
        Err(_) => jni::sys::JNI_FALSE,
    }
}

/// S9 精修：棋盘格 + 抠图 + 画笔光标，光标坐标在图片像素空间
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRenderRefineBytes<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    cx: jfloat,
    cy: jfloat,
    radius: jfloat,
    erase: jboolean,
) -> JByteArray<'a> {
    let started = std::time::Instant::now();
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let mut guard = CANVAS.lock().unwrap();
        let canvas = guard.as_mut().ok_or("尚未 init")?;
        let assets_guard = ASSETS.lock().unwrap();
        let assets = assets_guard.as_ref().ok_or("尚未 setImages")?;
        let (width, height, format) = (canvas.width, canvas.height, canvas.format);
        let cursor = if radius > 0.5 { Some((cx as f64, cy as f64, radius as f64)) } else { None };
        render_canvas(canvas, assets, width, height, format, |scene, w, h| {
            build_refine_fit(scene, &assets.cut, cursor, erase != 0, w, h, &Theme::default());
        })
    }));
    match result {
        Ok(Ok(bytes)) => {
            log::info!("refine {}px 用时 {:.1}ms", radius as i32, started.elapsed().as_secs_f64() * 1000.0);
            env.byte_array_from_slice(&bytes).unwrap_or_default()
        }
        Ok(Err(e)) => {
            log::error!("refine 失败: {e}");
            JByteArray::default()
        }
        Err(_) => JByteArray::default(),
    }
}

/// S8 换背景预览：`useImage` 时 photo 槽当背景图（已由 nativeSetImages 上传）
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeRenderBgBytes<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    argb: jint,
    use_image: jboolean,
    bright: jfloat,
) -> JByteArray<'a> {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let mut guard = CANVAS.lock().unwrap();
        let canvas = guard.as_mut().ok_or("尚未 init")?;
        let assets_guard = ASSETS.lock().unwrap();
        let assets = assets_guard.as_ref().ok_or("尚未 setImages")?;
        let (width, height, format) = (canvas.width, canvas.height, canvas.format);
        render_canvas(canvas, assets, width, height, format, |scene, w, h| {
            let bg = if use_image != 0 { Some((&assets.photo, bright as f64)) } else { None };
            build_bg_fit(scene, &assets.cut, bg, argb as u32, w, h);
        })
    }));
    match result {
        Ok(Ok(bytes)) => env.byte_array_from_slice(&bytes).unwrap_or_default(),
        Ok(Err(e)) => {
            log::error!("bg 失败: {e}");
            JByteArray::default()
        }
        Err(_) => JByteArray::default(),
    }
}

/// 最近一帧渲染耗时（毫秒，含 readback）
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_changebg_render_VelloNative_nativeLastRenderMs(_env: JNIEnv, _class: JClass) -> jfloat {
    LAST_MICROS.load(std::sync::atomic::Ordering::Relaxed) as f32 / 1000.0
}
