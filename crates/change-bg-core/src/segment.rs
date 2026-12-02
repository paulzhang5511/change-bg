//! 前景分割：ONNX 推理，输出与原图同尺寸的 alpha 蒙版。

use std::path::Path;

use anyhow::Result;
use image::imageops::FilterType;
use image::{GrayImage, RgbImage};
use ndarray::Array4;
use ort::session::Session;
use ort::session::builder::GraphOptimizationLevel;
use ort::value::Tensor;

use crate::model::ModelKind;

pub struct Segmenter {
    session: Session,
    kind: ModelKind,
}

impl Segmenter {
    pub fn new(model_path: &Path, kind: ModelKind) -> Result<Self> {
        let session = Session::builder()?
            .with_optimization_level(GraphOptimizationLevel::Level3)?
            .with_intra_threads(num_threads())?
            .commit_from_file(model_path)?;
        Ok(Self { session, kind })
    }

    /// 返回 alpha 蒙版：255 = 前景，0 = 背景，中间值为半透明边缘。
    pub fn alpha(&mut self, img: &RgbImage) -> Result<GrayImage> {
        let (w, h) = img.dimensions();
        let side = self.kind.input_size() as usize;
        let mean = self.kind.mean();
        let std = self.kind.std();

        // 预处理：resize 到模型输入尺寸，RGB，(x/255 - mean) / std，CHW。
        let resized =
            image::imageops::resize(img, side as u32, side as u32, FilterType::Triangle);
        let mut data = vec![0f32; 3 * side * side];
        for (y, row) in resized.rows().enumerate() {
            for (x, px) in row.enumerate() {
                for c in 0..3 {
                    data[c * side * side + y * side + x] =
                        (px.0[c] as f32 / 255.0 - mean[c]) / std[c];
                }
            }
        }
        let array = Array4::<f32>::from_shape_vec((1, 3, side, side), data)?;
        let tensor = Tensor::from_array(array)?;

        let outputs = self.session.run(ort::inputs![tensor])?;
        let (shape, mask) = outputs[0].try_extract_tensor::<f32>()?;
        anyhow::ensure!(shape.len() == 4, "意外的输出形状: {shape:?}");
        let mh = shape[2] as u32;
        let mw = shape[3] as u32;

        // 后处理：BiRefNet 输出 logits 需 sigmoid；其余模型 min-max 归一化（与 rembg 一致）。
        let mut gray = GrayImage::new(mw, mh);
        if self.kind.sigmoid_output() {
            for (i, p) in gray.pixels_mut().enumerate() {
                let v = 1.0 / (1.0 + (-mask[i]).exp());
                p.0 = [(v * 255.0).clamp(0.0, 255.0) as u8];
            }
        } else {
            let min = mask.iter().cloned().fold(f32::INFINITY, f32::min);
            let max = mask.iter().cloned().fold(f32::NEG_INFINITY, f32::max);
            let range = (max - min).max(1e-6);
            for (i, p) in gray.pixels_mut().enumerate() {
                let v = ((mask[i] - min) / range * 255.0).clamp(0.0, 255.0) as u8;
                p.0 = [v];
            }
        }

        // 还原到原图尺寸。
        Ok(image::imageops::resize(&gray, w, h, FilterType::CatmullRom))
    }
}

fn num_threads() -> usize {
    std::thread::available_parallelism()
        .map(|n| n.get())
        .unwrap_or(4)
        .min(8)
}

/// 对 alpha 做可分离盒式模糊（两遍近似高斯），用于柔化边缘。
/// `radius` 为像素半径，0 表示不处理。
pub fn feather(alpha: &GrayImage, radius: u32) -> GrayImage {
    if radius == 0 {
        return alpha.clone();
    }
    let (w, h) = alpha.dimensions();
    let mut src = alpha.as_raw().iter().map(|&v| v as u32).collect::<Vec<_>>();
    let mut dst = vec![0u32; src.len()];
    let r = radius as usize;
    for _ in 0..2 {
        box_blur_1d(&src, &mut dst, w as usize, h as usize, r, true);
        box_blur_1d(&dst, &mut src, w as usize, h as usize, r, false);
    }
    GrayImage::from_raw(w, h, src.iter().map(|&v| v as u8).collect()).unwrap()
}

fn box_blur_1d(src: &[u32], dst: &mut [u32], w: usize, h: usize, r: usize, horizontal: bool) {
    let (lines, len) = if horizontal { (h, w) } else { (w, h) };
    let idx = |line: usize, i: usize| if horizontal { line * w + i } else { i * w + line };
    for line in 0..lines {
        // 窗口为 [i-r, i+r]（截断到边界），滑窗前缀和 O(n)。
        let mut sum: u32 = (0..=r.min(len - 1)).map(|i| src[idx(line, i)]).sum();
        let mut count = (r.min(len - 1) + 1) as u32;
        for i in 0..len {
            dst[idx(line, i)] = sum / count;
            // 从 i 滑到 i+1：右端进 i+1+r，左端出 i-r。
            if i + r + 1 < len {
                sum += src[idx(line, i + r + 1)];
                count += 1;
            }
            if i >= r {
                sum -= src[idx(line, i - r)];
                count -= 1;
            }
        }
    }
}