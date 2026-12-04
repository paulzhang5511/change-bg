//! DPI 回归：同一画布尺寸下，`ui`（设备密度）变化时屏幕元素应按比例缩放。
//!
//! 关注三类「屏幕元素」：左右对比分割线、拖拽把手、精修画笔圆环。
//! 参考：Android 420dpi ≈ 2.625x，560dpi ≈ 3.5x；mdpi = 1x。

use cherry_render::{build_editor_fit, build_refine_fit, pixmap_from_rgba, ImageHandle, Theme};
use vello_cpu::{PixmapMut, RenderContext, Resources};

const W: u16 = 600;
const H: u16 = 400;

fn white_w(cut: &image::RgbaImage) -> u32 {
    // 抠图不透明、原图同样不透明，分割线是纯白；统计顶部一行连续白色列的宽度
    let y = 6;
    (0..W as u32)
        .filter(|x| {
            let p = cut.get_pixel(*x, y).0;
            p[0] >= 250 && p[1] >= 250 && p[2] >= 250 && p[3] >= 250
        })
        .count() as u32
}

fn pink_w(rows: &[u32]) -> u32 {
    rows.iter().copied().max().unwrap_or(0)
}

fn pink_in_row(img: &image::RgbaImage, y: u32) -> u32 {
    (0..W as u32)
        .filter(|x| {
            let p = img.get_pixel(*x, y).0;
            // 主题粉 0xFFEC5A93
            (p[0] as i32 - 0xEC).abs() < 18
                && (p[1] as i32 - 0x5A).abs() < 18
                && (p[2] as i32 - 0x93).abs() < 18
                && p[3] > 200
        })
        .count() as u32
}

fn render_editor(ui: f64) -> image::RgbaImage {
    let cut = pixmap_from_rgba(vec![90u8; (W as usize) * (H as usize) * 4], W as u32, H as u32, true);
    let photo = pixmap_from_rgba(vec![200u8; (W as usize) * (H as usize) * 4], W as u32, H as u32, false);
    let mut ctx = RenderContext::new(W, H);
    build_editor_fit(
        &mut ctx,
        &ImageHandle::new(photo, false),
        &ImageHandle::new(cut, true),
        0.5,
        W as f64,
        H as f64,
        &Theme::default(),
        ui,
    );
    let mut buf = vec![0u8; (W as usize) * (H as usize) * 4];
    ctx.flush();
    {
        let target = PixmapMut::new(W, H, &mut buf).unwrap();
        ctx.render(target, &mut Resources::new());
    }
    image::RgbaImage::from_raw(W as u32, H as u32, buf).unwrap()
}

fn render_refine(ui: f64) -> image::RgbaImage {
    let cut = pixmap_from_rgba(vec![90u8; (W as usize) * (H as usize) * 4], W as u32, H as u32, true);
    let mut ctx = RenderContext::new(W, H);
    build_refine_fit(
        &mut ctx,
        &ImageHandle::new(cut, true),
        Some((300.0, 200.0, 40.0)),
        true,
        W as f64,
        H as f64,
        &Theme::default(),
        ui,
    );
    let mut buf = vec![0u8; (W as usize) * (H as usize) * 4];
    ctx.flush();
    {
        let target = PixmapMut::new(W, H, &mut buf).unwrap();
        ctx.render(target, &mut Resources::new());
    }
    image::RgbaImage::from_raw(W as u32, H as u32, buf).unwrap()
}

#[test]
fn split_line_and_handle_scale_with_density() {
    let one = render_editor(1.0);
    let three = render_editor(3.0);

    let line_1 = white_w(&one);
    let line_3 = white_w(&three);
    eprintln!("分割线宽：1x={line_1}px 3x={line_3}px");
    assert!(line_1 >= 2 && line_1 <= 4, "1x 分割线应约 2.4px，实际 {line_1}");
    assert!(
        line_3 >= line_1 * 2,
        "3x 分割线应按密度变粗：1x={line_1}px, 3x={line_3}px"
    );

    let handle_1 = pink_in_row(&one, H as u32 / 2);
    let handle_3 = pink_in_row(&three, H as u32 / 2);
    eprintln!("把手直径：1x={handle_1}px 3x={handle_3}px");
    assert!(
        handle_3 >= handle_1 * 2,
        "3x 把手应更大：1x={handle_1}px, 3x={handle_3}px"
    );
}

#[test]
fn refine_ring_scales_with_density() {
    let one = render_refine(1.0);
    let three = render_refine(3.0);

    // 沿画笔圆环正上方竖直扫描，统计粉色厚度
    let thickness = |img: &image::RgbaImage| -> u32 {
        let mut n = 0;
        for y in 150..170 {
            let p = img.get_pixel(300, y).0;
            let is_pink = (p[0] as i32 - 0xEC).abs() < 24
                && (p[1] as i32 - 0x5A).abs() < 24
                && (p[2] as i32 - 0x93).abs() < 24
                && p[3] > 200;
            if is_pink {
                n += 1;
            }
        }
        n
    };
    let t1 = thickness(&one);
    let t3 = thickness(&three);
    eprintln!("画笔环厚：1x={t1}px 3x={t3}px");
    assert!(t1 >= 1, "1x 应画出画笔圆环，实际厚度 {t1}");
    assert!(t3 >= t1 * 2, "3x 画笔环应更粗：1x={t1}px, 3x={t3}px");
    let _ = pink_w(&[t1]);
}
