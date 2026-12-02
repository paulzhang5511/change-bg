//! change-bg-core：跨平台（Android / PC）本地 AI 抠图 + 背景替换核心库。
//!
//! 流程：显著性分割模型 (ONNX) 推理得到前景 alpha 蒙版 -> 与新背景合成。
//! 全部推理在本地完成，不上传任何图片；核心库不依赖任何平台特定 API。
//!
//! 模型均为可商用的 Apache-2.0 开源权重（U2Net / U2Netp / ISNet）。

pub mod compose;
pub mod model;
pub mod process;
pub mod segment;

pub use compose::{Background, composite, cutout};
pub use model::{ModelKind, ensure_model};
pub use process::{OutputMode, ProcessOptions, Stats, process};
pub use segment::Segmenter;