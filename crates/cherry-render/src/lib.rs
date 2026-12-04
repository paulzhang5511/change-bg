//! CherryCut 2D 画布（纯 CPU：vello_cpu 0.4）
//!
//! 一套图层代码（棋盘格 → 抠图 → 原图对照 / 背景 / 画笔光标）直接画到 `vello_cpu::RenderContext`：
//! 设备上用 JNI 复用一个 RenderContext + Resources + 输出缓冲，逐帧 `reset()` 后重画，
//! 桌面/CI 上同一份代码可离屏渲染出 PNG 做像素回归。

pub use vello_cpu::{kurbo, peniko};

#[cfg(target_os = "android")]
pub mod android;

use std::sync::Arc;

use vello_cpu::kurbo::{Affine, Rect};
use vello_cpu::peniko::{Color, ImageAlphaType, ImageSampler};
use vello_cpu::{Image, ImageSource, PixelMetadata, Pixmap, RenderContext};

/// 图片句柄：CPU 后端直接吃 `Pixmap`，不需要上传纹理
#[derive(Clone)]
pub struct ImageHandle {
    pixmap: Arc<Pixmap>,
    transparent: bool,
}

impl ImageHandle {
    pub fn pixmap(p: Arc<Pixmap>) -> Self {
        Self { pixmap: p, transparent: true }
    }

    pub fn new(p: Arc<Pixmap>, transparent: bool) -> Self {
        Self { pixmap: p, transparent }
    }

    pub fn width(&self) -> f64 {
        self.pixmap.width() as f64
    }

    pub fn height(&self) -> f64 {
        self.pixmap.height() as f64
    }

    fn brush(&self) -> Image {
        let _ = self.transparent;
        Image {
            image: ImageSource::Pixmap(self.pixmap.clone()),
            sampler: ImageSampler::default(),
        }
    }
}

/// 把 RGBA 字节包装成 vello 的 Pixmap（`transparent` 用于标记带 alpha 的抠图）
pub fn pixmap_from_rgba(rgba: Vec<u8>, width: u32, height: u32, transparent: bool) -> Arc<Pixmap> {
    assert_eq!(
        rgba.len(),
        (width * height * 4) as usize,
        "像素数与尺寸不匹配"
    );
    Arc::new(Pixmap::from_parts(
        rgba,
        width as u16,
        height as u16,
        PixelMetadata::new(ImageAlphaType::Alpha, transparent),
    ))
}

/// 主题色（与 Compose 端保持一致）
#[derive(Debug, Clone, Copy)]
pub struct Theme {
    pub checker_light: u32,
    pub checker_dark: u32,
    pub pink: u32,
    pub pink_deep: u32,
    pub ink: u32,
}

impl Default for Theme {
    fn default() -> Self {
        Self {
            checker_light: 0xFFFF_FFFF,
            checker_dark: 0xFFF2_F0F5,
            pink: 0xFFEC_5A93,
            pink_deep: 0xFFE0_437A,
            ink: 0xFF3A3340,
        }
    }
}

fn color(argb: u32) -> Color {
    Color::from_rgba8(
        (argb >> 16) as u8,
        (argb >> 8) as u8,
        argb as u8,
        (argb >> 24) as u8,
    )
}

fn fill_rect(ctx: &mut RenderContext, argb: u32, rect: Rect) {
    ctx.set_paint(color(argb));
    ctx.fill_rect(&rect);
}

fn draw_image(ctx: &mut RenderContext, img: &ImageHandle, transform: Affine) {
    ctx.set_paint(img.brush());
    ctx.set_transform(transform);
    ctx.fill_rect(&Rect::new(0.0, 0.0, img.width(), img.height()));
    ctx.reset_transform();
}

fn clip_rect(ctx: &mut RenderContext, rect: Rect) {
    ctx.push_clip_rect(&rect);
}

fn pop_clip(ctx: &mut RenderContext) {
    ctx.pop_clip();
}

fn fill_circle(ctx: &mut RenderContext, center: (f64, f64), radius: f64) {
    let path = circle_path(center, radius);
    ctx.fill_path(&path);
}

/// 外圆顺时针 + 内圆逆时针，nonzero 规则下中间挖空
fn ring_path(center: (f64, f64), radius: f64, thickness: f64) -> kurbo::BezPath {
    let inner = (radius - thickness).max(0.2);
    let mut path = circle_path(center, radius);
    let (cx, cy) = center;
    let k = inner * 0.552_284_749_8_f64;
    path.move_to((cx + inner, cy));
    path.curve_to((cx + inner, cy - k), (cx + k, cy - inner), (cx, cy - inner));
    path.curve_to((cx - k, cy - inner), (cx - inner, cy - k), (cx - inner, cy));
    path.curve_to((cx - inner, cy + k), (cx - k, cy + inner), (cx, cy + inner));
    path.curve_to((cx + k, cy + inner), (cx + inner, cy + k), (cx + inner, cy));
    path
}

fn circle_path(center: (f64, f64), radius: f64) -> kurbo::BezPath {
    let mut path = kurbo::BezPath::new();
    let (cx, cy) = center;
    let k = radius * 0.552_284_749_8_f64;
    path.move_to((cx + radius, cy));
    path.curve_to((cx + radius, cy + k), (cx + k, cy + radius), (cx, cy + radius));
    path.curve_to((cx - k, cy + radius), (cx - radius, cy + k), (cx - radius, cy));
    path.curve_to((cx - radius, cy - k), (cx - k, cy - radius), (cx, cy - radius));
    path.curve_to((cx + k, cy - radius), (cx + radius, cy - k), (cx + radius, cy));
    path
}

/// 棋盘格：先铺浅色底，再填深色方块
pub fn draw_checkerboard(ctx: &mut RenderContext, w: f64, h: f64, cell: f64, theme: &Theme) {
    fill_rect(ctx, theme.checker_light, Rect::new(0.0, 0.0, w, h));
    ctx.set_paint(color(theme.checker_dark));
    let mut y = 0.0;
    let mut row = 0;
    while y < h {
        let mut x = if row % 2 == 0 { 0.0 } else { cell };
        while x < w {
            let x1 = (x + cell).min(w);
            let y1 = (y + cell).min(h);
            ctx.fill_rect(&Rect::new(x, y, x1, y1));
            x += cell * 2.0;
        }
        y += cell;
        row += 1;
    }
}

/// 棋盘格边长跟着画布宽度走，避免窄屏密到看不见（约 1/18 宽）；
/// 下限 8dp，用 ui（设备密度）换算成像素。
fn checker_cell(target_w: f64, ui: f64) -> f64 {
    (target_w / 18.0).max(8.0 * ui)
}

/// S6 预览（按图片尺寸）：棋盘格 + 抠图 + 左半原图对照 + 分割线与把手
/// `ui` 是设备密度（1.0 = mdpi），用于把分割线/把手这类「屏幕元素」按 dp 换算成像素。
pub fn build_editor_scene(
    ctx: &mut RenderContext,
    photo: &ImageHandle,
    cut: &ImageHandle,
    frac: f64,
    theme: &Theme,
    ui: f64,
) {
    let w = cut.width();
    let h = cut.height();
    draw_checkerboard(ctx, w, h, checker_cell(w, ui), theme);
    draw_image(ctx, cut, Affine::IDENTITY);

    let split = w * frac.clamp(0.0, 1.0);
    let photo_h = photo.height();
    let photo_w = (w / photo.width() * photo_h).min(w);
    clip_rect(ctx, Rect::new(0.0, 0.0, split, h));
    draw_image(ctx, photo, Affine::translate((0.0, (h - photo_h) * 0.5)).then_scale(w / photo_w));
    pop_clip(ctx);

    fill_rect(ctx, 0xFFFF_FFFF, Rect::new(split - 1.2 * ui, 0.0, split + 1.2 * ui, h));

    let (cx, cy) = (split, h * 0.5);
    ctx.set_paint(color(theme.pink));
    fill_circle(ctx, (cx, cy), 10.0 * ui);
    ctx.set_paint(color(0xFFFF_FFFF));
    fill_circle(ctx, (cx, cy), 7.5 * ui);
    ctx.set_paint(color(theme.pink));
    fill_circle(ctx, (cx, cy), 3.5 * ui);
}

/// S6 预览（适配预览框尺寸）：图片等比居中（letterbox），棋盘格铺满
pub fn build_editor_fit(
    ctx: &mut RenderContext,
    photo: &ImageHandle,
    cut: &ImageHandle,
    frac: f64,
    target_w: f64,
    target_h: f64,
    theme: &Theme,
    ui: f64,
) {
    let w = cut.width();
    let h = cut.height();
    let scale = (target_w / w).min(target_h / h);
    let dx = (target_w - w * scale) * 0.5;
    let dy = (target_h - h * scale) * 0.5;
    let tr = Affine::translate((dx, dy)).then_scale(scale);

    draw_checkerboard(ctx, target_w, target_h, checker_cell(target_w, ui), theme);
    draw_image(ctx, cut, tr);

    let split = dx + w * scale * frac.clamp(0.0, 1.0);
    clip_rect(ctx, Rect::new(dx, dy, split, dy + h * scale));
    draw_image(ctx, photo, tr);
    pop_clip(ctx);

    // 分割线贯穿整个预览区，把手落在垂直中点
    fill_rect(ctx, 0xFFFF_FFFF, Rect::new(split - 1.2 * ui, 0.0, split + 1.2 * ui, target_h));

    let (cx, cy) = (split, target_h * 0.5);
    ctx.set_paint(color(theme.pink));
    fill_circle(ctx, (cx, cy), 10.0 * ui);
    ctx.set_paint(color(0xFFFF_FFFF));
    fill_circle(ctx, (cx, cy), 7.5 * ui);
    ctx.set_paint(color(theme.pink));
    fill_circle(ctx, (cx, cy), 3.5 * ui);
}

/// S8 换背景预览：背景（纯色 或 图片 cover + 亮度）→ 抠图（contain）
pub fn build_bg_fit(
    ctx: &mut RenderContext,
    cut: &ImageHandle,
    bg: Option<(&ImageHandle, f64)>,
    color_argb: u32,
    target_w: f64,
    target_h: f64,
) {
    match bg {
        Some((bg, bright)) => {
            let scale = (target_w / bg.width()).max(target_h / bg.height());
            let dx = (target_w - bg.width() * scale) * 0.5;
            let dy = (target_h - bg.height() * scale) * 0.5;
            draw_image(ctx, bg, Affine::translate((dx, dy)).then_scale(scale));
            // 与 Compose 版一致的 6% 白纱 + 亮度滑杆
            let alpha = (0.06 + bright.clamp(0.0, 0.5)).clamp(0.0, 1.0);
            fill_rect(ctx, (((alpha * 255.0) as u32) << 24) | 0x00FF_FFFF, Rect::new(0.0, 0.0, target_w, target_h));
        }
        None => {
            fill_rect(ctx, color_argb, Rect::new(0.0, 0.0, target_w, target_h));
        }
    }

    let scale = (target_w / cut.width()).min(target_h / cut.height());
    let dx = (target_w - cut.width() * scale) * 0.5;
    let dy = (target_h - cut.height() * scale) * 0.5;
    draw_image(ctx, cut, Affine::translate((dx, dy)).then_scale(scale));
}

/// S9 精修：棋盘格 + 抠图（等比居中）+ 画笔光标
pub fn build_refine_fit(
    ctx: &mut RenderContext,
    cut: &ImageHandle,
    cursor: Option<(f64, f64, f64)>,
    erase: bool,
    target_w: f64,
    target_h: f64,
    theme: &Theme,
    ui: f64,
) {
    let w = cut.width();
    let h = cut.height();
    let scale = (target_w / w).min(target_h / h);
    let dx = (target_w - w * scale) * 0.5;
    let dy = (target_h - h * scale) * 0.5;
    let tr = Affine::translate((dx, dy)).then_scale(scale);

    draw_checkerboard(ctx, target_w, target_h, checker_cell(target_w, ui), theme);
    draw_image(ctx, cut, tr);

    if let Some((cx, cy, r)) = cursor {
        if r > 0.5 {
            ctx.set_paint(color(if erase { theme.pink } else { 0xFF2F_B89B }));
            ctx.fill_path(&ring_path((cx, cy), r, 2.5 * ui));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use vello_cpu::{PixmapMut, Resources};

    #[test]
    fn cpu_backend_renders_pixels() {
        let photo = pixmap_from_rgba(vec![255; 200 * 120 * 4], 200, 120, false);
        let cut = pixmap_from_rgba(vec![128; 200 * 120 * 4], 200, 120, true);

        let mut ctx = RenderContext::new(200, 120);
        build_editor_scene(&mut ctx, &ImageHandle::new(photo, false), &ImageHandle::new(cut, true), 0.34, &Theme::default(), 2.0);

        let mut resources = Resources::new();
        let mut buf = vec![0u8; 200 * 120 * 4];
        ctx.flush();
        {
            let target = PixmapMut::new(200, 120, &mut buf).unwrap();
            ctx.render(target, &mut resources);
        }

        // 画布最左列应当被原图（不透明白）覆盖，右半应能看到抠图
        let px = |x: usize, y: usize| {
            let i = (y * 200 + x) * 4;
            [buf[i], buf[i + 1], buf[i + 2], buf[i + 3]]
        };
        assert!(px(0, 60)[3] > 200, "左半应被原图覆盖");
        assert!(px(190, 60)[3] > 200, "右半应有抠图");
    }
}
