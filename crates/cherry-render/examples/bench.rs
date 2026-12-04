//! 简单基准：同一套图层在不同画布尺寸下的 CPU 光栅化耗时（GPU 端同构）。
use cherry_render::{build_editor_scene, pixmap_from_rgba, ImageHandle, Theme};
use std::time::Instant;
use vello_cpu::{PixmapMut, RenderContext, Resources};

fn main() {
    for (w, h) in [(1067u32, 600u32), (2048, 2048), (3000, 4000)] {
        let photo = pixmap_from_rgba(vec![200; (w * h * 4) as usize], w, h, false);
        let cut = pixmap_from_rgba(vec![120; (w * h * 4) as usize], w, h, true);
        let mut ctx = RenderContext::new(w as u16, h as u16);
        build_editor_scene(&mut ctx, &ImageHandle::pixmap(photo), &ImageHandle::pixmap(cut), 0.34, &Theme::default(), 1.0);
        let mut buf = vec![0u8; (w * h * 4) as usize];
        let target = PixmapMut::new(w as u16, h as u16, &mut buf).unwrap();
        let mut resources = Resources::new();
        let t = Instant::now();
        ctx.render(target, &mut resources);
        println!("{w}x{h}: {:.2} ms", t.elapsed().as_secs_f64() * 1000.0);
    }
}
