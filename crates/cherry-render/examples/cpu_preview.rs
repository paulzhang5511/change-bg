//! CPU 后端离屏预览（vello_cpu 0.4）：与 GPU 完全相同的图层代码，输出 PNG 便于对比。
//!
//! `cargo run -p cherry-render --example cpu_preview -- <photo> <cut> <out.png>`

use std::path::PathBuf;

use cherry_render::{build_editor_scene, pixmap_from_rgba, ImageHandle, Theme};
use vello_cpu::{PixmapMut, RenderContext, Resources};

fn load_rgba(path: &str) -> (Vec<u8>, u32, u32) {
    let img = image::open(path).expect("读取图片失败").to_rgba8();
    let (w, h) = img.dimensions();
    (img.into_raw(), w, h)
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let photo_path = args.get(1).cloned().unwrap_or_else(|| "design/assets/portrait.jpg".into());
    let cut_path = args.get(2).cloned().unwrap_or_else(|| "design/assets/cut_portrait.png".into());
    let out_path = PathBuf::from(args.get(3).cloned().unwrap_or_else(|| "examples/cherry_vello_cpu.png".into()));

    let (photo_rgba, pw, ph) = load_rgba(&photo_path);
    let (cut_rgba, cw, ch) = load_rgba(&cut_path);
    let photo = pixmap_from_rgba(photo_rgba, pw, ph, false);
    let cut = pixmap_from_rgba(cut_rgba, cw, ch, true);

    let (w, h) = (cw, ch);
    let mut ctx = RenderContext::new(w as u16, h as u16);
    build_editor_scene(&mut ctx, &ImageHandle::pixmap(photo), &ImageHandle::pixmap(cut), 0.34, &Theme::default(), 1.0);

    let mut buf = vec![0u8; (w * h * 4) as usize];
    {
        let target = PixmapMut::new(w as u16, h as u16, &mut buf).expect("target");
        let mut resources = Resources::new();
        ctx.render(target, &mut resources);
    }

    let img = image::RgbaImage::from_raw(w, h, buf).expect("rgba");
    if let Some(dir) = out_path.parent() {
        let _ = std::fs::create_dir_all(dir);
    }
    img.save(&out_path).expect("save png");
    println!("written {} ({}x{})", out_path.display(), w, h);
}
