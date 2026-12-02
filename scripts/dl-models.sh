#!/usr/bin/env bash
# 多连接分段并行下载（绕过镜像对单长连接的限速）
set -uo pipefail
cd "$HOME/Library/Caches/change-bg"

dl() {
  local url=$1 size=$2 out=$3 n=8
  local chunk=$(( (size + n - 1) / n ))
  local pids=()
  for i in $(seq 0 $((n-1))); do
    local start=$((i*chunk))
    local end=$((start+chunk-1))
    [ "$end" -ge "$size" ] && end=$((size-1))
    curl -sL --retry 3 --max-time 600 -r "${start}-${end}" "$url" -o "${out}.part$i" &
    pids+=($!)
  done
  local fail=0
  for p in "${pids[@]}"; do wait "$p" || fail=1; done
  if [ "$fail" -ne 0 ]; then echo "FAIL $out"; return 1; fi
  cat "${out}.part0" "${out}.part1" "${out}.part2" "${out}.part3" \
      "${out}.part4" "${out}.part5" "${out}.part6" "${out}.part7" > "$out"
  rm -f "${out}.part"*
  local actual=$(stat -f%z "$out")
  if [ "$actual" -ne "$size" ]; then echo "SIZE-MISMATCH $out ($actual != $size)"; return 1; fi
  echo "OK $out ($actual bytes)"
}

dl "https://hf-mirror.com/onnx-community/MVANet-ONNX/resolve/main/onnx/model_quantized.onnx" 141076272 mvanet.onnx
dl "https://hf-mirror.com/onnx-community/ormbg-ONNX/resolve/main/onnx/model.onnx" 176116019 ormbg.onnx
dl "https://hf-mirror.com/onnx-community/BiRefNet-ONNX/resolve/main/onnx/model.onnx" 972666916 birefnet.onnx