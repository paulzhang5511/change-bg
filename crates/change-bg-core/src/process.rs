//! 高层流水线：读图 -> 分割 -> 合成 -> 写盘。CLI 与 FFI 共用。

use std::path::{Path, PathBuf};
use std::time::Instant;

use anyhow::{Context, Result};

use crate::compose::{self, Background};
use crate::model::ModelKind;
use crate::segment::{self, Segmenter};

/// 输出模式。
pub enum OutputMode {
    /// 纯色背景：#RRGGBB 或颜色名
    Color(String),
    /// 图片背景（cover 缩放裁剪）
    BgImage(PathBuf),
    /// 透明底 PNG
    Transparent,
    /// 灰度 alpha 蒙版
    Matte,
}

pub struct ProcessOptions {
    pub model_path: PathBuf,
    pub kind: ModelKind,
    pub mode: OutputMode,
    /// 边缘羽化半径（像素）
    pub feather: u32,
    /// 是否做边缘颜色去污（消除白边/色晕）。背景复杂且出现偏色时可关闭。
    pub defringe: bool,
}

/// 耗时统计（毫秒）。
#[derive(Debug, Clone, Copy, Default)]
pub struct Stats {
    pub load_ms: u64,
    pub infer_ms: u64,
    pub total_ms: u64,
    pub width: u32,
    pub height: u32,
}

/// 复用已加载的 [`Segmenter`] 处理单张图片（批量场景摊薄模型加载成本）。
pub fn process_with(
    segmenter: &mut Segmenter,
    input: &Path,
    output: &Path,
    mode: &OutputMode,
    feather: u32,
    defringe: bool,
) -> Result<Stats> {
    let t0 = Instant::now();
    let img = image::open(input)
        .with_context(|| format!("无法打开输入图片: {}", input.display()))?
        .to_rgb8();
    let (w, h) = img.dimensions();

    let t1 = Instant::now();
    let mut alpha = segmenter.alpha(&img)?;
    let infer_ms = t1.elapsed().as_millis() as u64;
    if feather > 0 {
        alpha = segment::feather(&alpha, feather);
    }
    // 颜色去污：反解边缘真实前景色，消除换底后的白边/色晕。
    let img = if defringe {
        std::borrow::Cow::Owned(compose::decontaminate(&img, &alpha))
    } else {
        std::borrow::Cow::Borrowed(&img)
    };
    let img = img.as_ref();

    let save = || -> anyhow::Result<()> {
        match mode {
            OutputMode::Matte => alpha.save(output)?,
            OutputMode::Transparent => compose::cutout(&img, &alpha)?.save(output)?,
            OutputMode::Color(c) => {
                let color = Background::parse_color(c)?;
                let bg = image::RgbImage::from_pixel(w, h, color);
                compose::composite(&img, &alpha, &bg)?.save(output)?;
            }
            OutputMode::BgImage(path) => {
                let bg_img = image::open(path)
                    .with_context(|| format!("无法打开背景图片: {}", path.display()))?;
                let bg = match Background::from_image(&bg_img, w, h) {
                    Background::Image(im) => im,
                    _ => unreachable!(),
                };
                compose::composite(&img, &alpha, &bg)?.save(output)?;
            }
        }
        Ok(())
    };
    save().with_context(|| format!("无法写入输出图片: {}", output.display()))?;

    Ok(Stats {
        load_ms: 0,
        infer_ms,
        total_ms: t0.elapsed().as_millis() as u64,
        width: w,
        height: h,
    })
}

/// 一次性处理：加载模型 + 处理单张图片。
pub fn process(input: &Path, output: &Path, opts: &ProcessOptions) -> Result<Stats> {
    let t0 = Instant::now();
    let mut segmenter = Segmenter::new(&opts.model_path, opts.kind)?;
    let load_ms = t0.elapsed().as_millis() as u64;
    let mut stats = process_with(
        &mut segmenter,
        input,
        output,
        &opts.mode,
        opts.feather,
        opts.defringe,
    )?;
    stats.load_ms = load_ms;
    stats.total_ms = t0.elapsed().as_millis() as u64;
    Ok(stats)
}