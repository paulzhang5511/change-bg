//! change-bg CLI（PC）：本地 AI 抠图并替换图片背景。
//!
//! 示例：
//!   change-bg in.jpg -o out.png --color "#F8C8DC"
//!   change-bg in.jpg -o out.jpg --bg-image beach.jpg --model-kind u2net
//!   change-bg in.jpg -o cutout.png --transparent
//!   change-bg in.jpg -o mask.png --matte

use std::path::PathBuf;

use anyhow::{Context, Result};
use clap::{Args, Parser};

use change_bg_core::{ModelKind, OutputMode, ProcessOptions, ensure_model, process};

#[derive(Parser)]
#[command(name = "change-bg", version, about = "本地 AI 抠图，替换图片背景（不上传图片，模型可商用）")]
struct Cli {
    /// 输入图片路径
    input: PathBuf,

    /// 输出图片路径（透明底/蒙版建议用 .png）
    #[arg(short, long)]
    output: PathBuf,

    #[command(flatten)]
    mode: Mode,

    /// 模型：birefnet-lite（默认，质量最好）/ birefnet / isnet-general-use / u2net / u2netp（轻量）
    #[arg(long, default_value = "birefnet-lite")]
    model_kind: String,

    /// 自定义 ONNX 模型文件路径（默认按 --model-kind 自动下载）
    #[arg(long)]
    model: Option<PathBuf>,

    /// 边缘羽化半径（像素），0 为不羽化
    #[arg(long, default_value_t = 0)]
    feather: u32,

    /// 关闭边缘颜色去污（默认开启；复杂背景出现偏色时可关闭）
    #[arg(long)]
    no_defringe: bool,
}

#[derive(Args)]
#[group(multiple = false)]
struct Mode {
    /// 纯色背景：#RRGGBB 或 white/black/red/green/blue/pink
    #[arg(long)]
    color: Option<String>,

    /// 图片背景（cover 模式缩放裁剪）
    #[arg(long)]
    bg_image: Option<PathBuf>,

    /// 输出透明底 PNG（保留 alpha 通道）
    #[arg(long)]
    transparent: bool,

    /// 只输出灰度 alpha 蒙版
    #[arg(long)]
    matte: bool,
}

fn main() -> Result<()> {
    let cli = Cli::parse();

    let kind = ModelKind::parse(&cli.model_kind)?;
    let cache = dirs::cache_dir()
        .context("无法定位用户缓存目录")?
        .join("change-bg");
    let model_path = ensure_model(&cache, kind, cli.model.as_deref())?;

    let mode = if cli.mode.matte {
        OutputMode::Matte
    } else if cli.mode.transparent {
        OutputMode::Transparent
    } else if let Some(p) = cli.mode.bg_image {
        OutputMode::BgImage(p)
    } else {
        OutputMode::Color(cli.mode.color.unwrap_or_else(|| "white".into()))
    };

    let opts = ProcessOptions {
        model_path,
        kind,
        mode,
        feather: cli.feather,
        defringe: !cli.no_defringe,
    };
    let stats = process(&cli.input, &cli.output, &opts)?;

    eprintln!(
        "完成: {} ({}x{}) | 模型加载 {:.1}s, 推理 {:.1}s, 总计 {:.1}s",
        cli.output.display(),
        stats.width,
        stats.height,
        stats.load_ms as f64 / 1000.0,
        stats.infer_ms as f64 / 1000.0,
        stats.total_ms as f64 / 1000.0,
    );
    Ok(())
}