//! CherryCut 2D 画布（vello 0.4 家族）
//!
//! 同一份图层代码（棋盘格 → 抠图 → 原图对照 → 分割线/把手）可渲染到两条后端：
//! * `vello_gpu`（wgpu 30，Vulkan/Metal/DX12）—— 正式 App 用；
//! * `vello_cpu`  —— 老 GPU / 桌面验证 / CI 兜底。
//!
//! 两端共用 `Painter` 抽象，避免布局逻辑出现两套实现。

pub use vello_gpu::{kurbo, peniko};

#[cfg(target_os = "android")]
pub mod android;

use std::sync::Arc;

use vello_gpu::kurbo::{Affine, Rect};
use vello_gpu::peniko::{Color, ImageAlphaType, ImageSampler};
use vello_gpu::PixelMetadata;
use vello_gpu::{Image, ImageSource, Pixmap, TextureId, TextureRegion};

/// 图片句柄：CPU 直接吃 `Pixmap`；GPU 必须用已上传的纹理（vello GPU 不支持 pixmap 源）
#[derive(Clone)]
pub enum ImageHandle {
    Pixmap(Arc<Pixmap>),
    Texture { id: u32, width: u32, height: u32, transparent: bool },
}

impl ImageHandle {
    pub fn pixmap(p: Arc<Pixmap>) -> Self {
        ImageHandle::Pixmap(p)
    }

    pub fn width(&self) -> f64 {
        match self {
            ImageHandle::Pixmap(p) => p.width() as f64,
            ImageHandle::Texture { width, .. } => *width as f64,
        }
    }

    pub fn height(&self) -> f64 {
        match self {
            ImageHandle::Pixmap(p) => p.height() as f64,
            ImageHandle::Texture { height, .. } => *height as f64,
        }
    }
}

/// 抽象画布：GPU（vello_gpu::Scene）与 CPU（vello_cpu::RenderContext）都实现它
pub trait Painter {
    fn set_color(&mut self, argb: u32);
    fn fill_rect(&mut self, rect: Rect);
    fn draw_image(&mut self, img: &ImageHandle, transform: Affine);
    fn clip_rect(&mut self, rect: Rect);
    fn pop_clip(&mut self);
    fn fill_circle(&mut self, center: (f64, f64), radius: f64);
    /// 空心圆环（画笔光标）：外圆 + 反向内圆，nonzero 填充规则下形成环
    fn fill_ring(&mut self, center: (f64, f64), radius: f64, thickness: f64);
}

impl Painter for vello_gpu::Scene {
    fn set_color(&mut self, argb: u32) {
        self.set_paint(color(argb));
    }

    fn fill_rect(&mut self, rect: Rect) {
        vello_gpu::Scene::fill_rect(self, &rect);
    }

    fn draw_image(&mut self, img: &ImageHandle, transform: Affine) {
        let source = match img {
            ImageHandle::Pixmap(p) => ImageSource::Pixmap(Arc::new((**p).clone())),
            ImageHandle::Texture { id, transparent, .. } => {
                ImageSource::external_texture(TextureId(*id as u64), TextureRegion::Full, *transparent)
            }
        };
        self.set_paint(Image { image: source, sampler: ImageSampler::default() });
        self.set_transform(transform);
        vello_gpu::Scene::fill_rect(self, &Rect::new(0.0, 0.0, img.width(), img.height()));
        self.reset_transform();
    }

    fn clip_rect(&mut self, rect: Rect) {
        vello_gpu::Scene::push_clip_rect(self, &rect);
    }

    fn pop_clip(&mut self) {
        vello_gpu::Scene::pop_clip(self);
    }

    fn fill_circle(&mut self, center: (f64, f64), radius: f64) {
        let path = circle_path(center, radius);
        self.fill_path(&path);
    }

    fn fill_ring(&mut self, center: (f64, f64), radius: f64, thickness: f64) {
        let path = ring_path(center, radius, thickness);
        self.fill_path(&path);
    }
}

impl Painter for vello_cpu::RenderContext {
    fn set_color(&mut self, argb: u32) {
        self.set_paint(color(argb));
    }

    fn fill_rect(&mut self, rect: Rect) {
        vello_cpu::RenderContext::fill_rect(self, &rect);
    }

    fn draw_image(&mut self, img: &ImageHandle, transform: Affine) {
        let ImageHandle::Pixmap(p) = img else {
            // CPU 兜底路径只接受 Pixmap；纹理句柄说明调用方选错了后端
            return;
        };
        let brush = Image {
            image: ImageSource::Pixmap(Arc::new((**p).clone())),
            sampler: ImageSampler::default(),
        };
        self.set_paint(brush);
        self.set_transform(transform);
        vello_cpu::RenderContext::fill_rect(self, &Rect::new(0.0, 0.0, img.width(), img.height()));
        self.reset_transform();
    }

    fn clip_rect(&mut self, rect: Rect) {
        vello_cpu::RenderContext::push_clip_rect(self, &rect);
    }

    fn pop_clip(&mut self) {
        vello_cpu::RenderContext::pop_clip(self);
    }

    fn fill_circle(&mut self, center: (f64, f64), radius: f64) {
        let path = circle_path(center, radius);
        self.fill_path(&path);
    }

    fn fill_ring(&mut self, center: (f64, f64), radius: f64, thickness: f64) {
        let path = ring_path(center, radius, thickness);
        self.fill_path(&path);
    }
}

/// 主题色（与 Compose 端 Color.kt 保持一致）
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

/// 外圆顺时针 + 内圆逆时针，nonzero 规则下中间挖空
fn ring_path(center: (f64, f64), radius: f64, thickness: f64) -> kurbo::BezPath {
    let inner = (radius - thickness).max(0.2);
    let mut path = circle_path(center, radius);
    let (cx, cy) = center;
    let k = inner * 0.552_284_749_8_f64;
    // 逆序：从右侧出发向上，方向与外圆相反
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

fn color(argb: u32) -> Color {
    Color::from_rgba8(
        (argb >> 16) as u8,
        (argb >> 8) as u8,
        argb as u8,
        (argb >> 24) as u8,
    )
}

/// RGBA8（非预乘）像素 → `Pixmap`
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

/// 棋盘格（模拟透明底）
pub fn draw_checkerboard<P: Painter>(p: &mut P, w: f64, h: f64, cell: f64, theme: &Theme) {
    p.set_color(theme.checker_light);
    p.fill_rect(Rect::new(0.0, 0.0, w, h));
    p.set_color(theme.checker_dark);
    let mut y = 0.0;
    let mut row = 0;
    while y < h {
        let mut x = if row % 2 == 0 { 0.0 } else { cell };
        while x < w {
            let x1 = (x + cell).min(w);
            let y1 = (y + cell).min(h);
            p.fill_rect(Rect::new(x, y, x1, y1));
            x += cell * 2.0;
        }
        y += cell;
        row += 1;
    }
}

/// S6 预览：棋盘格 + 抠图 + 左半原图对照 + 分割线与把手
pub fn build_editor_scene<P: Painter>(
    p: &mut P,
    photo: &ImageHandle,
    cut: &ImageHandle,
    frac: f64,
    theme: &Theme,
) {
    let w = cut.width();
    let h = cut.height();
    draw_checkerboard(p, w, h, 9.0, theme);

    p.draw_image(cut, Affine::IDENTITY);

    let split = (w * frac).clamp(0.0, w);
    p.clip_rect(Rect::new(0.0, 0.0, split, h));
    p.draw_image(photo, Affine::IDENTITY);
    p.pop_clip();

    // 分割线
    p.set_color(0xFFFF_FFFF);
    p.fill_rect(Rect::new(split - 1.2, 0.0, split + 1.2, h));

    // 圆形把手：粉底 + 白圈 + 粉心
    let (cx, cy) = (split, h * 0.5);
    p.set_color(theme.pink);
    p.fill_circle((cx, cy), 15.0);
    p.set_color(0xFFFF_FFFF);
    p.fill_circle((cx, cy), 12.5);
    p.set_color(theme.pink);
    p.fill_circle((cx, cy), 6.0);
}

/// S9 精修：抠图 + 笔刷圆点（`strokes` 为画布坐标 (x, y, radius)）
pub fn build_refine_scene<P: Painter>(
    p: &mut P,
    cut: &ImageHandle,
    strokes: &[(f64, f64, f64)],
    theme: &Theme,
) {
    let w = cut.width();
    let h = cut.height();
    draw_checkerboard(p, w, h, 9.0, theme);
    p.draw_image(cut, Affine::IDENTITY);
    p.set_color(0x33EC_5A93);
    for (x, y, r) in strokes {
        p.fill_rect(Rect::new(x - r, y - r, x + r, y + r));
    }
}

/// S8 换背景预览：背景（纯色 或 图片 cover + 亮度）→ 抠图（contain）
pub fn build_bg_fit<P: Painter>(
    p: &mut P,
    cut: &ImageHandle,
    bg: Option<(&ImageHandle, f64)>,
    color: u32,
    target_w: f64,
    target_h: f64,
) {
    match bg {
        Some((bg, bright)) => {
            let scale = (target_w / bg.width()).max(target_h / bg.height());
            let dx = (target_w - bg.width() * scale) * 0.5;
            let dy = (target_h - bg.height() * scale) * 0.5;
            p.draw_image(bg, Affine::translate((dx, dy)).then_scale(scale));
            // 与 Compose 版一致的 6% 白纱 + 亮度滑杆
            let alpha = (0.06 + bright.clamp(0.0, 0.5)).clamp(0.0, 1.0);
            p.set_color((((alpha * 255.0) as u32) << 24) | 0x00FF_FFFF);
            p.fill_rect(Rect::new(0.0, 0.0, target_w, target_h));
        }
        None => {
            p.set_color(color);
            p.fill_rect(Rect::new(0.0, 0.0, target_w, target_h));
        }
    }

    let scale = (target_w / cut.width()).min(target_h / cut.height());
    let dx = (target_w - cut.width() * scale) * 0.5;
    let dy = (target_h - cut.height() * scale) * 0.5;
    p.draw_image(cut, Affine::translate((dx, dy)).then_scale(scale));
}

/// S9 精修：棋盘格 + 抠图（等比居中）+ 画笔光标
pub fn build_refine_fit<P: Painter>(
    p: &mut P,
    cut: &ImageHandle,
    cursor: Option<(f64, f64, f64)>,
    erase: bool,
    target_w: f64,
    target_h: f64,
    theme: &Theme,
) {
    let w = cut.width();
    let h = cut.height();
    let scale = (target_w / w).min(target_h / h);
    let dx = (target_w - w * scale) * 0.5;
    let dy = (target_h - h * scale) * 0.5;
    let tr = Affine::translate((dx, dy)).then_scale(scale);

    draw_checkerboard(p, target_w, target_h, (target_w / 18.0).max(8.0), theme);
    p.draw_image(cut, tr);

    if let Some((cx, cy, r)) = cursor {
        if r > 0.5 {
            p.set_color(if erase { theme.pink } else { 0xFF2F_B89B });
            p.fill_ring((cx, cy), r, 2.5);
        }
    }
}

/// 适配 Surface 尺寸的 S6 预览：图片等比居中（letterbox），棋盘格铺满整个 Surface
pub fn build_editor_fit<P: Painter>(
    p: &mut P,
    photo: &ImageHandle,
    cut: &ImageHandle,
    frac: f64,
    target_w: f64,
    target_h: f64,
    theme: &Theme,
) {
    let w = cut.width() as f64;
    let h = cut.height() as f64;
    let scale = (target_w / w).min(target_h / h);
    let dx = (target_w - w * scale) * 0.5;
    let dy = (target_h - h * scale) * 0.5;
    let tr = Affine::translate((dx, dy)).then_scale(scale);

    // 棋盘格尺寸跟着画布宽度走，避免窄屏上密到看不见（约 1/18 宽）
    draw_checkerboard(p, target_w, target_h, (target_w / 18.0).max(8.0), theme);

    p.draw_image(cut, tr);

    let split = dx + w * scale * frac.clamp(0.0, 1.0);
    p.clip_rect(Rect::new(dx, dy, split, dy + h * scale));
    p.draw_image(photo, tr);
    p.pop_clip();

    // 分割线贯穿整个预览区（与 Compose 实现一致），把手落在垂直中点
    p.set_color(0xFFFF_FFFF);
    p.fill_rect(Rect::new(split - 1.2, 0.0, split + 1.2, target_h));

    let (cx, cy) = (split, target_h * 0.5);
    p.set_color(theme.pink);
    p.fill_circle((cx, cy), 17.0);
    p.set_color(0xFFFF_FFFF);
    p.fill_circle((cx, cy), 14.0);
    p.set_color(theme.pink);
    p.fill_circle((cx, cy), 6.5);
}

#[cfg(test)]
mod tests {
    use super::*;
    use vello_cpu::{PixmapMut, RenderContext, Resources};

    #[test]
    fn cpu_backend_renders_pixels() {
        let photo = pixmap_from_rgba(vec![255; 200 * 120 * 4], 200, 120, false);
        let cut = pixmap_from_rgba(vec![128; 200 * 120 * 4], 200, 120, true);

        let mut ctx = RenderContext::new(200, 120);
        build_editor_scene(&mut ctx, &ImageHandle::pixmap(photo), &ImageHandle::pixmap(cut), 0.34, &Theme::default());

        let mut resources = Resources::new();
        let mut buf = vec![0u8; 200 * 120 * 4];
        {
            let target = PixmapMut::new(200, 120, &mut buf).unwrap();
            ctx.render(target, &mut resources);
        }

        // 分割线附近应当是白色，画布最左列应当是原图（不透明）
        let px = |x: usize, y: usize| {
            let i = (y * 200 + x) * 4;
            [buf[i], buf[i + 1], buf[i + 2], buf[i + 3]]
        };
        assert_eq!(px(0, 60)[3], 255, "左列应为不透明原图");
    }
}
