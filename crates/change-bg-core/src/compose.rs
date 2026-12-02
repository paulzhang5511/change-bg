//! 背景合成：纯色 / 图片背景 / 透明底输出。

use anyhow::{Result, bail};
use image::imageops::FilterType;
use image::{DynamicImage, GrayImage, Rgb, RgbImage, Rgba, RgbaImage};

pub enum Background {
    /// 纯色背景
    Color(Rgb<u8>),
    /// 图片背景（cover 模式缩放裁剪到原图尺寸）
    Image(RgbImage),
    /// 透明底（输出 RGBA PNG）
    Transparent,
}

impl Background {
    /// 解析颜色：支持 "#RRGGBB"、"RRGGBB" 及常见颜色名。
    pub fn parse_color(s: &str) -> Result<Rgb<u8>> {
        let named = match s.to_ascii_lowercase().as_str() {
            "white" => Some([255, 255, 255]),
            "black" => Some([0, 0, 0]),
            "red" => Some([220, 60, 60]),
            "green" => Some([80, 180, 100]),
            "blue" => Some([70, 130, 220]),
            "pink" => Some([248, 200, 220]),
            _ => None,
        };
        if let Some(rgb) = named {
            return Ok(Rgb(rgb));
        }
        let hex = s.trim_start_matches('#');
        if hex.len() == 6 && hex.chars().all(|c| c.is_ascii_hexdigit()) {
            let r = u8::from_str_radix(&hex[0..2], 16)?;
            let g = u8::from_str_radix(&hex[2..4], 16)?;
            let b = u8::from_str_radix(&hex[4..6], 16)?;
            return Ok(Rgb([r, g, b]));
        }
        bail!("无法解析颜色: {s}（支持 #RRGGBB 或 white/black/red/green/blue/pink）")
    }

    /// 图片背景按 cover 模式缩放裁剪到目标尺寸。
    pub fn from_image(img: &DynamicImage, w: u32, h: u32) -> Self {
        let resized = img.resize_to_fill(w, h, FilterType::Lanczos3);
        Self::Image(resized.to_rgb8())
    }
}

/// 前景 + alpha 与背景做线性合成：out = fg * a + bg * (1 - a)。
/// 透明底时请改用 [`cutout`]。
pub fn composite(fg: &RgbImage, alpha: &GrayImage, bg: &RgbImage) -> Result<RgbImage> {
    check_dims(fg, alpha, bg)?;
    let (w, h) = fg.dimensions();
    let mut out = RgbImage::new(w, h);
    for (o, (f, (a, b))) in out
        .pixels_mut()
        .zip(fg.pixels().zip(alpha.pixels().zip(bg.pixels())))
    {
        let a = a.0[0] as u32;
        for c in 0..3 {
            o.0[c] = ((f.0[c] as u32 * a + b.0[c] as u32 * (255 - a) + 127) / 255) as u8;
        }
    }
    Ok(out)
}

/// 输出带 alpha 通道的透明底前景。
pub fn cutout(fg: &RgbImage, alpha: &GrayImage) -> Result<RgbaImage> {
    anyhow::ensure!(fg.dimensions() == alpha.dimensions(), "前景与蒙版尺寸不一致");
    let (w, h) = fg.dimensions();
    let mut out = RgbaImage::new(w, h);
    for (o, (f, a)) in out.pixels_mut().zip(fg.pixels().zip(alpha.pixels())) {
        *o = Rgba([f.0[0], f.0[1], f.0[2], a.0[0]]);
    }
    Ok(out)
}

fn check_dims(fg: &RgbImage, alpha: &GrayImage, bg: &RgbImage) -> Result<()> {
    anyhow::ensure!(fg.dimensions() == alpha.dimensions(), "前景与蒙版尺寸不一致");
    anyhow::ensure!(fg.dimensions() == bg.dimensions(), "前景与背景尺寸不一致");
    Ok(())
}

/// 颜色去污（defringe）：消除半透明边缘混入的原背景色（典型为白边/白晕）。
///
/// 原理：边缘像素 I = F·a + B·(1-a)，其中 B 为原图背景色。
/// 用低 alpha 区域估计 B，再反解真实前景色 F = (I - (1-a)·B) / a。
///
/// 背景色按 **网格分区** 估计（而非全局单一值），因此对背景颜色随空间变化的
/// 图片（渐变背景、室内场景、虚化自然背景）也能得到正确的去污色，
/// 避免用错误背景色反解导致的偏色/棕褐色残留。
/// 某网格内低 alpha 样本不足时，回退到全局背景色。
pub fn decontaminate(fg: &RgbImage, alpha: &GrayImage) -> RgbImage {
    let (w, h) = fg.dimensions();
    if alpha.dimensions() != (w, h) {
        return fg.clone();
    }
    let Some(global) = estimate_background(fg, alpha) else {
        return fg.clone();
    };

    // 网格：每格约 128px，最多 16x16。
    let cols = (w as usize / 128).clamp(1, 16);
    let rows = (h as usize / 128).clamp(1, 16);

    // 每格背景色；样本不足的格子用全局值兜底
    let mut grid: Vec<[f32; 3]> = vec![global; cols * rows];
    let mut buckets: Vec<Vec<[u8; 3]>> = vec![Vec::new(); cols * rows];
    for (y, row) in fg.rows().enumerate() {
        let gy = (y * rows / h as usize).min(rows - 1);
        let arow: Vec<u8> = alpha.rows().nth(y).unwrap().map(|p| p.0[0]).collect();
        for (x, f) in row.enumerate() {
            if arow[x] < 8 {
                buckets[gy * cols + (x * cols / w as usize).min(cols - 1)].push(f.0);
            }
        }
    }
    for (i, bucket) in buckets.iter_mut().enumerate() {
        if bucket.len() < 200 {
            continue; // 样本不足，保留全局兜底值
        }
        let mut bg = [0f32; 3];
        for c in 0..3 {
            let mut ch: Vec<u8> = bucket.iter().map(|s| s[c]).collect();
            ch.sort_unstable();
            bg[c] = ch[ch.len() / 2] as f32;
        }
        grid[i] = bg;
    }

    // 双线性插值取每个像素处的背景色，避免相邻格子硬切换产生色块。
    let cell = |gx: usize, gy: usize| grid[gy.clamp(0, rows - 1) * cols + gx.clamp(0, cols - 1)];
    let bg_at = |x: usize, y: usize| -> [f32; 3] {
        // 格子中心的坐标单位：gx = x/cols 尺度
        let fx = (x as f32 + 0.5) * cols as f32 / w as f32 - 0.5;
        let fy = (y as f32 + 0.5) * rows as f32 / h as f32 - 0.5;
        let x0 = fx.floor();
        let y0 = fy.floor();
        let tx = fx - x0;
        let ty = fy - y0;
        let ix0 = x0 as isize;
        let iy0 = y0 as isize;
        let g = |gx: isize, gy: isize| cell(gx.max(0) as usize, gy.max(0) as usize);
        let a = g(ix0, iy0);
        let b = g(ix0 + 1, iy0);
        let c = g(ix0, iy0 + 1);
        let d = g(ix0 + 1, iy0 + 1);
        let mut out = [0f32; 3];
        for k in 0..3 {
            let top = a[k] * (1.0 - tx) + b[k] * tx;
            let bot = c[k] * (1.0 - tx) + d[k] * tx;
            out[k] = top * (1.0 - ty) + bot * ty;
        }
        out
    };

    let mut out = fg.clone();
    for (y, row) in out.rows_mut().enumerate() {
        let arow: Vec<u8> = alpha.rows().nth(y).unwrap().map(|p| p.0[0]).collect();
        let frow: Vec<[u8; 3]> = fg.rows().nth(y).unwrap().map(|p| p.0).collect();
        for (x, o) in row.enumerate() {
            let a = arow[x] as f32 / 255.0;
            if a <= 0.004 || a >= 0.996 {
                continue; // 全透明/全不透明像素无需处理
            }
            let bg = bg_at(x, y);
            for c in 0..3 {
                let v = (frow[x][c] as f32 - (1.0 - a) * bg[c]) / a;
                o.0[c] = v.clamp(0.0, 255.0) as u8;
            }
        }
    }
    out
}

/// 用 alpha≈0 的像素估计原背景色（逐通道中位数，抗离群点）。
/// 背景样本不足（<0.5%）时返回 None，跳过去污。
fn estimate_background(fg: &RgbImage, alpha: &GrayImage) -> Option<[f32; 3]> {
    let total = (fg.width() * fg.height()) as usize;
    let mut samples: Vec<[u8; 3]> = Vec::new();
    let step = (total / 50_000).max(1); // 最多采样 ~5 万像素
    for (i, (f, a)) in fg.pixels().zip(alpha.pixels()).enumerate() {
        if i % step == 0 && a.0[0] < 8 {
            samples.push(f.0);
        }
    }
    if samples.len() * 200 < total / step.max(1) {
        return None;
    }
    let mut bg = [0f32; 3];
    for c in 0..3 {
        let mut ch: Vec<u8> = samples.iter().map(|s| s[c]).collect();
        ch.sort_unstable();
        bg[c] = ch[ch.len() / 2] as f32;
    }
    Some(bg)
}