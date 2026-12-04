//! cherry-render 像素回归：用 vello_cpu 后端把 S6 / S8 / S9 三张预览渲染成基准图并与 golden 比对。
//!
//! 目的：同一份图层代码（GPU 与 CPU 共用）改布局/颜色/圆角时，不用上真机就能发现回归。
//! 刷新基准：`CHERRY_GOLDEN_REFRESH=1 cargo test -p cherry-render --test golden`

use std::path::PathBuf;
use std::sync::Arc;

use cherry_render::{
    build_bg_fit, build_editor_fit, build_refine_fit, pixmap_from_rgba, ImageHandle, Theme,
};
use vello_cpu::{Pixmap, PixmapMut, RenderContext, Resources};

const TOLERANCE: u8 = 10; // 单通道最大差
const OUTLIER_RATIO: f64 = 0.005; // 允许 0.5% 噪声像素

fn asset(name: &str) -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../../design/assets").join(name)
}

fn load(name: &str, transparent: bool) -> Arc<Pixmap> {
    let img = image::open(asset(name))
        .unwrap_or_else(|e| panic!("读取 {} 失败: {e}", name))
        .to_rgba8();
    let (w, h) = img.dimensions();
    pixmap_from_rgba(img.into_raw(), w, h, transparent)
}

fn render(width: u16, height: u16, build: impl FnOnce(&mut RenderContext, f64, f64)) -> image::RgbaImage {
    let mut ctx = RenderContext::new(width, height);
    build(&mut ctx, width as f64, height as f64);
    let mut buf = vec![0u8; width as usize * height as usize * 4];
    {
        let target = PixmapMut::new(width, height, &mut buf).expect("target");
        let mut resources = Resources::new();
        ctx.render(target, &mut resources);
    }
    image::RgbaImage::from_raw(width as u32, height as u32, buf).expect("rgba")
}

fn check(name: &str, actual: &image::RgbaImage) {
    let path = PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("tests/golden")
        .join(format!("{name}.png"));

    if std::env::var("CHERRY_GOLDEN_REFRESH").is_ok() {
        actual.save(&path).expect("写入 golden 失败");
        eprintln!("已刷新基准 {}", path.display());
        return;
    }

    let expected = image::open(&path)
        .unwrap_or_else(|e| panic!("缺少基准 {}: {e}（用 CHERRY_GOLDEN_REFRESH=1 生成）", path.display()))
        .to_rgba8();
    assert_eq!(actual.dimensions(), expected.dimensions(), "{name} 尺寸变了");

    let mut outliers = 0usize;
    let mut max_diff = 0u8;
    let mut sum = 0u64;
    for (a, b) in actual.pixels().zip(expected.pixels()) {
        let mut diff = 0u8;
        for c in 0..4 {
            let d = (a[c] as i16 - b[c] as i16).unsigned_abs() as u8;
            diff = diff.max(d);
            sum += d as u64;
        }
        max_diff = max_diff.max(diff);
        if diff > TOLERANCE {
            outliers += 1;
        }
    }

    let ratio = outliers as f64 / (actual.width() * actual.height()) as f64;
    eprintln!(
        "{name}: 平均通道差 {:.2}，最大差 {max_diff}，超容忍像素 {:.3}%",
        sum as f64 / (actual.width() as f64 * actual.height() as f64 * 4.0),
        ratio * 100.0
    );
    assert!(
        ratio <= OUTLIER_RATIO,
        "{name} 回归：{:.3}% 像素超出容忍（上限 {:.1}%）",
        ratio * 100.0,
        OUTLIER_RATIO * 100.0
    );
}

#[test]
fn s6_editor_fit_matches_golden() {
    let photo = load("portrait.jpg", false);
    let cut = load("cut_portrait.png", true);
    let img = render(600, 800, |ctx, w, h| {
        build_editor_fit(
            ctx,
            &ImageHandle::pixmap(photo.clone()),
            &ImageHandle::pixmap(cut.clone()),
            0.34,
            w, h,
            &Theme::default(),
            1.0,
        );
    });
    check("s6_editor", &img);
}

#[test]
fn s8_bg_image_matches_golden() {
    let bg = load("beach.jpg", false);
    let cut = load("cut_portrait.png", true);
    let img = render(600, 800, |ctx, w, h| {
        build_bg_fit(
            ctx,
            &ImageHandle::pixmap(cut.clone()),
            Some((&ImageHandle::pixmap(bg.clone()), 0.3)),
            0,
            w, h,
        );
    });
    check("s8_bg", &img);
}

#[test]
fn s9_refine_matches_golden() {
    let cut = load("cut_hard.png", true);
    let img = render(600, 800, |ctx, w, h| {
        build_refine_fit(
            ctx,
            &ImageHandle::pixmap(cut.clone()),
            Some((300.0, 400.0, 40.0)),
            true,
            w, h,
            &Theme::default(),
            1.0,
        );
    });
    check("s9_refine", &img);
}
