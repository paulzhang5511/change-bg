//! 离屏渲染 PoC：把 S6 编辑器预览用 vello_gpu 画到 RGBA8 纹理，读回像素存 PNG。
//!
//! 运行：`cargo run -p cherry-render --example offscreen -- <photo> <cut> <out.png>`

use std::path::PathBuf;

use cherry_render::{build_editor_scene, pixmap_from_rgba, ImageHandle, Theme};
use vello_gpu::{RenderOptions, RenderTarget, RenderTargetConfig, Renderer, Scene, TextureBindings};

fn load_rgba(path: &str) -> (Vec<u8>, u32, u32) {
    let img = image::open(path).expect("读取图片失败").to_rgba8();
    let (w, h) = img.dimensions();
    (img.into_raw(), w, h)
}

fn main() {
    env_logger::init();
    let args: Vec<String> = std::env::args().collect();
    let photo_path = args.get(1).cloned().unwrap_or_else(|| "examples/portrait.jpg".into());
    let cut_path = args.get(2).cloned().unwrap_or_else(|| "examples/cut_portrait.png".into());
    let out_path = PathBuf::from(args.get(3).cloned().unwrap_or_else(|| "examples/cherry_vello_preview.png".into()));

    let (photo_rgba, pw, ph) = load_rgba(&photo_path);
    let (cut_rgba, cw, ch) = load_rgba(&cut_path);
    let photo = pixmap_from_rgba(photo_rgba, pw, ph, false);
    let cut = pixmap_from_rgba(cut_rgba, cw, ch, true);

    let width = cw;
    let height = ch;
    let format = wgpu::TextureFormat::Rgba8UnormSrgb;

    let mut scene = Scene::new(width as u16, height as u16);
    build_editor_scene(&mut scene, &ImageHandle::pixmap(photo), &ImageHandle::pixmap(cut), 0.34, &Theme::default());
    // 额外的校验图层：整图右移 0 像素铺一次（确保图片编码路径被真实走到）

    let pixels = pollster::block_on(render_offscreen(scene, width, height, format));
    save_png(&out_path, width, height, &pixels);
    println!("written {}", out_path.display());
}

async fn render_offscreen(scene: Scene, width: u32, height: u32, format: wgpu::TextureFormat) -> Vec<u8> {
    let instance = wgpu::Instance::new(wgpu::InstanceDescriptor::new_without_display_handle());
    let adapter = instance
        .request_adapter(&wgpu::RequestAdapterOptions {
            power_preference: wgpu::PowerPreference::HighPerformance,
            ..Default::default()
        })
        .await
        .expect("no adapter");
    eprintln!("adapter: {:?}", adapter.get_info());
    let (device, queue) = adapter
        .request_device(&wgpu::DeviceDescriptor::default())
        .await
        .expect("no device");

    let texture = device.create_texture(&wgpu::TextureDescriptor {
        label: Some("vello-out"),
        size: wgpu::Extent3d { width, height, depth_or_array_layers: 1 },
        mip_level_count: 1,
        sample_count: 1,
        dimension: wgpu::TextureDimension::D2,
        format,
        usage: wgpu::TextureUsages::RENDER_ATTACHMENT | wgpu::TextureUsages::COPY_SRC,
        view_formats: &[],
    });
    let view = texture.create_view(&wgpu::TextureViewDescriptor::default());

    let config = RenderTargetConfig { format, width: width as u16, height: height as u16 };
    let (mut renderer, mut resources) = Renderer::new(&device, &queue, &config);

    let mut encoder = device.create_command_encoder(&wgpu::CommandEncoderDescriptor { label: Some("vello") });
    let bindings = TextureBindings::new();
    renderer
        .render(
            &scene,
            &mut resources,
            &mut encoder,
            RenderTarget { view: &view, depth_view: None },
            &bindings,
            RenderOptions::default(),
        )
        .expect("vello render failed");
    queue.submit([encoder.finish()]);

    // 读回
    let unpadded = width * 4;
    let padded = unpadded.div_ceil(256) * 256;
    let buffer = device.create_buffer(&wgpu::BufferDescriptor {
        label: Some("readback"),
        size: (padded * height) as u64,
        usage: wgpu::BufferUsages::COPY_DST | wgpu::BufferUsages::MAP_READ,
        mapped_at_creation: false,
    });
    let mut enc = device.create_command_encoder(&wgpu::CommandEncoderDescriptor { label: Some("copy") });
    enc.copy_texture_to_buffer(
        wgpu::TexelCopyTextureInfo {
            texture: &texture,
            mip_level: 0,
            origin: wgpu::Origin3d::ZERO,
            aspect: wgpu::TextureAspect::All,
        },
        wgpu::TexelCopyBufferInfo {
            buffer: &buffer,
            layout: wgpu::TexelCopyBufferLayout {
                offset: 0,
                bytes_per_row: Some(padded),
                rows_per_image: Some(height),
            },
        },
        wgpu::Extent3d { width, height, depth_or_array_layers: 1 },
    );
    queue.submit([enc.finish()]);

    let slice = buffer.slice(..);
    let (tx, rx) = std::sync::mpsc::channel();
    slice.map_async(wgpu::MapMode::Read, move |r| { let _ = tx.send(r); });
    device.poll(wgpu::PollType::Wait { submission_index: None, timeout: None }).expect("poll");
    rx.recv().unwrap().expect("map failed");

    let mapped = slice.get_mapped_range().expect("mapped range");
    let mut rgba = Vec::with_capacity((unpadded * height) as usize);
    for row in 0..height {
        let start = (row * padded) as usize;
        rgba.extend_from_slice(&mapped[start..start + unpadded as usize]);
    }
    drop(mapped);
    buffer.unmap();
    rgba
}

fn save_png(path: &PathBuf, w: u32, h: u32, rgba: &[u8]) {
    let buf = image::RgbaImage::from_raw(w, h, rgba.to_vec()).expect("rgba buffer");
    if let Some(dir) = path.parent() {
        let _ = std::fs::create_dir_all(dir);
    }
    buf.save(path).expect("save png");
}
