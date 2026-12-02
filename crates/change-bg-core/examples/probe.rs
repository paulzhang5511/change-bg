//! 探测模型原始输出范围：判断输出是 logits（需 sigmoid）还是已激活概率。
//! 用法: cargo run --release -p change-bg-core --example probe -- <model.onnx> <image> <input_size>

use ndarray::Array4;
use ort::session::Session;
use ort::value::Tensor;

fn main() -> anyhow::Result<()> {
    let args: Vec<String> = std::env::args().collect();
    let (model, image, side) = (&args[1], &args[2], args[3].parse::<usize>()?);
    let img = image::open(image)?.to_rgb8();
    let resized = image::imageops::resize(&img, side as u32, side as u32, image::imageops::FilterType::Triangle);
    let mean = [0.485f32, 0.456, 0.406];
    let std = [0.229f32, 0.224, 0.225];
    let mut data = vec![0f32; 3 * side * side];
    for (y, row) in resized.rows().enumerate() {
        for (x, px) in row.enumerate() {
            for c in 0..3 {
                data[c * side * side + y * side + x] = (px.0[c] as f32 / 255.0 - mean[c]) / std[c];
            }
        }
    }
    let mut session = Session::builder()?.commit_from_file(model)?;
    let names: Vec<String> = session.outputs.iter().map(|o| o.name.clone()).collect();
    let array = Array4::<f32>::from_shape_vec((1, 3, side, side), data)?;
    let outputs = session.run(ort::inputs![Tensor::from_array(array)?])?;
    for name in &names {
        let (shape, val) = outputs[name.as_str()].try_extract_tensor::<f32>()?;
        let min = val.iter().cloned().fold(f32::INFINITY, f32::min);
        let max = val.iter().cloned().fold(f32::NEG_INFINITY, f32::max);
        println!("{name}: shape={shape:?} min={min:.4} max={max:.4}");
    }
    Ok(())
}