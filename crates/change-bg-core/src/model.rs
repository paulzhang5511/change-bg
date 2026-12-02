//! 模型注册表与获取。全部为可商用的 Apache-2.0 开源模型。
//!
//! 核心库不假设缓存目录位置（Android 与 PC 不同），由调用方传入 `cache_dir`。

use std::fs;
use std::io::{Read, Write};
use std::path::{Path, PathBuf};

use anyhow::{Context, Result, bail};

/// 支持的分割模型。预处理参数与各自官方实现一致。
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum ModelKind {
    /// BiRefNet-lite（MIT）：1024 输入，发丝级边缘，质量最好，PC 默认。
    #[default]
    BiRefNetLite,
    /// BiRefNet 完整版（MIT）：1024 输入，~930MB，质量上限更高。
    BiRefNet,
    /// MVANet（MIT）：1024 输入，DIS5K SOTA（CVPR 2024），量化版 ~141MB。
    MVANet,
    /// ORMBG（Apache-2.0）：1024 输入，ISNet 架构，人像优化，~176MB。
    Ormbg,
    /// ISNet-general-use（Apache-2.0）：1024 输入，质量较好。
    IsnetGeneralUse,
    /// U2Net（Apache-2.0）：320 输入，速度快，质量均衡。
    U2Net,
    /// U2Netp（Apache-2.0）：320 输入，仅 ~4.7MB，移动端首选。
    U2Netp,
    /// BRIA RMBG-1.4（CC BY-NC 4.0，**仅限非商用评估**，商用需 BRIA 授权）。
    Rmbg14,
}

impl ModelKind {
    pub fn parse(s: &str) -> Result<Self> {
        match s.to_ascii_lowercase().replace(['-', '_'], "").as_str() {
            "birefnet" => Ok(Self::BiRefNet),
            "birefnetlite" => Ok(Self::BiRefNetLite),
            "mvanet" => Ok(Self::MVANet),
            "ormbg" => Ok(Self::Ormbg),
            "isnet" | "isnetgeneraluse" => Ok(Self::IsnetGeneralUse),
            "u2net" => Ok(Self::U2Net),
            "u2netp" => Ok(Self::U2Netp),
            "rmbg" | "rmbg14" | "rmbg1.4" => Ok(Self::Rmbg14),
            _ => bail!("未知模型: {s}（支持 birefnet-lite / birefnet / mvanet / ormbg / isnet-general-use / u2net / u2netp / rmbg-1.4）"),
        }
    }

    pub fn file_name(&self) -> &'static str {
        match self {
            Self::BiRefNetLite => "birefnet-lite.onnx",
            Self::BiRefNet => "birefnet.onnx",
            Self::MVANet => "mvanet.onnx",
            Self::Ormbg => "ormbg.onnx",
            Self::IsnetGeneralUse => "isnet-general-use.onnx",
            Self::U2Net => "u2net.onnx",
            Self::U2Netp => "u2netp.onnx",
            Self::Rmbg14 => "rmbg-1.4.onnx",
        }
    }

    pub fn input_size(&self) -> u32 {
        match self {
            Self::BiRefNetLite | Self::BiRefNet | Self::IsnetGeneralUse | Self::Rmbg14
            | Self::MVANet | Self::Ormbg => 1024,
            Self::U2Net | Self::U2Netp => 320,
        }
    }

    /// 归一化 mean（作用于 x/255 之后）。
    pub fn mean(&self) -> [f32; 3] {
        match self {
            Self::IsnetGeneralUse | Self::Rmbg14 => [0.5, 0.5, 0.5],
            Self::Ormbg => [0.0, 0.0, 0.0],
            _ => [0.485, 0.456, 0.406],
        }
    }

    /// 归一化 std。
    pub fn std(&self) -> [f32; 3] {
        match self {
            Self::IsnetGeneralUse | Self::Rmbg14 | Self::Ormbg => [1.0, 1.0, 1.0],
            _ => [0.229, 0.224, 0.225],
        }
    }

    /// 输出是否为 logits（需 sigmoid）；否则用 min-max 归一化。
    pub fn sigmoid_output(&self) -> bool {
        matches!(self, Self::BiRefNetLite | Self::BiRefNet)
    }

    /// 下载源：hf-mirror 镜像优先（国内可用），官方源兜底。
    pub fn urls(&self) -> Vec<String> {
        match self {
            Self::BiRefNetLite => vec![
                "https://hf-mirror.com/onnx-community/BiRefNet_lite-ONNX/resolve/main/onnx/model.onnx".into(),
                "https://huggingface.co/onnx-community/BiRefNet_lite-ONNX/resolve/main/onnx/model.onnx".into(),
            ],
            Self::BiRefNet => vec![
                "https://hf-mirror.com/onnx-community/BiRefNet-ONNX/resolve/main/onnx/model.onnx".into(),
                "https://huggingface.co/onnx-community/BiRefNet-ONNX/resolve/main/onnx/model.onnx".into(),
            ],
            Self::MVANet => vec![
                "https://hf-mirror.com/onnx-community/MVANet-ONNX/resolve/main/onnx/model_quantized.onnx".into(),
                "https://huggingface.co/onnx-community/MVANet-ONNX/resolve/main/onnx/model_quantized.onnx".into(),
            ],
            Self::Ormbg => vec![
                "https://hf-mirror.com/onnx-community/ormbg-ONNX/resolve/main/onnx/model.onnx".into(),
                "https://huggingface.co/onnx-community/ormbg-ONNX/resolve/main/onnx/model.onnx".into(),
            ],
            Self::Rmbg14 => vec![
                "https://hf-mirror.com/briaai/RMBG-1.4/resolve/main/onnx/model.onnx".into(),
                "https://huggingface.co/briaai/RMBG-1.4/resolve/main/onnx/model.onnx".into(),
            ],
            _ => {
                let f = self.file_name();
                vec![
                    format!("https://hf-mirror.com/tomjackson2023/rembg/resolve/main/{f}"),
                    format!("https://huggingface.co/tomjackson2023/rembg/resolve/main/{f}"),
                    format!("https://github.com/danielgatis/rembg/releases/download/v0.0.0/{f}"),
                ]
            }
        }
    }
}

/// 返回可用的模型文件路径。
/// - `custom` 为 Some 时直接使用（不存在则报错）；
/// - 否则在 `cache_dir` 中查找，缺失时自动下载。
pub fn ensure_model(cache_dir: &Path, kind: ModelKind, custom: Option<&Path>) -> Result<PathBuf> {
    if let Some(p) = custom {
        if !p.is_file() {
            bail!("模型文件不存在: {}", p.display());
        }
        return Ok(p.to_path_buf());
    }

    let dest = cache_dir.join(kind.file_name());
    if dest.is_file() {
        return Ok(dest);
    }

    fs::create_dir_all(cache_dir)?;
    let mut last_err = None;
    for url in kind.urls() {
        eprintln!("下载模型 {url} ...");
        match download(&url, &dest) {
            Ok(()) => {
                eprintln!("模型已保存到 {}", dest.display());
                return Ok(dest);
            }
            Err(e) => {
                eprintln!("下载失败: {e:#}");
                last_err = Some(e);
            }
        }
    }
    Err(last_err.unwrap_or_else(|| anyhow::anyhow!("没有可用的下载源")))
}

fn download(url: &str, dest: &Path) -> Result<()> {
    let resp = ureq::AgentBuilder::new()
        .timeout_connect(std::time::Duration::from_secs(15))
        .build()
        .get(url)
        .call()
        .with_context(|| format!("请求 {url} 失败"))?;

    let total = resp
        .header("Content-Length")
        .and_then(|v| v.parse::<u64>().ok())
        .unwrap_or(0);

    let tmp = dest.with_extension("onnx.part");
    let mut file = fs::File::create(&tmp)?;
    let mut reader = resp.into_reader();
    let mut buf = [0u8; 1 << 16];
    let mut done = 0u64;
    let mut last_pct = 0u64;
    loop {
        let n = reader.read(&mut buf)?;
        if n == 0 {
            break;
        }
        file.write_all(&buf[..n])?;
        done += n as u64;
        if total > 0 {
            let pct = done * 100 / total;
            if pct / 10 > last_pct / 10 {
                eprintln!("  {pct}% ({:.1} MB)", done as f64 / 1e6);
                last_pct = pct;
            }
        }
    }
    file.flush()?;
    drop(file);

    // 简单校验：最小的 u2netp 也有 ~4MB，避免把错误页面存成模型。
    let size = fs::metadata(&tmp)?.len();
    if size < 1024 * 1024 {
        fs::remove_file(&tmp).ok();
        bail!("下载内容过小 ({size} bytes)，不是有效模型");
    }
    fs::rename(&tmp, dest)?;
    Ok(())
}