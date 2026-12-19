#!/usr/bin/env bash
# 下载 Sherpa-ONNX 模型并解包到 app/src/main/assets/models/
# 模型不进仓库，每次构建现下（带缓存）。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CACHE="${MODELS_CACHE:-$ROOT/.models-cache}"
ASSETS="$ROOT/app/src/main/assets/models"

KWS_NAME="sherpa-onnx-kws-zipformer-wenetspeech-3.3M-2024-01-01"
ASR_NAME="sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23"
KWS_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/kws-models/$KWS_NAME.tar.bz2"
ASR_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$ASR_NAME.tar.bz2"

mkdir -p "$CACHE" "$ASSETS"

fetch() {
  local url="$1" out="$2"
  if [ -s "$out" ]; then
    echo "已缓存: $(basename "$out")"
    return 0
  fi
  echo "下载: $url"
  # 失败重试 3 次，断点续传（手机上网络容易抽风）
  for i in 1 2 3; do
    if curl -fL --retry 3 --retry-delay 5 -C - -o "$out" "$url"; then
      return 0
    fi
    echo "第 $i 次失败，重试..."
  done
  echo "下载失败: $url" >&2
  return 1
}

fetch "$KWS_URL" "$CACHE/$KWS_NAME.tar.bz2"
fetch "$ASR_URL" "$CACHE/$ASR_NAME.tar.bz2"

# 解包（目录已存在就跳过）
if [ ! -d "$CACHE/$KWS_NAME" ]; then
  tar -xjf "$CACHE/$KWS_NAME.tar.bz2" -C "$CACHE"
fi
if [ ! -d "$CACHE/$ASR_NAME" ]; then
  tar -xjf "$CACHE/$ASR_NAME.tar.bz2" -C "$CACHE"
fi

# 解包后的目录必须真有文件，否则说明包坏了
if [ ! -f "$CACHE/$KWS_NAME/tokens.txt" ]; then
  echo "KWS 模型目录不完整，重新解包..." >&2
  rm -rf "$CACHE/$KWS_NAME"
  tar -xjf "$CACHE/$KWS_NAME.tar.bz2" -C "$CACHE"
fi
if [ ! -f "$CACHE/$ASR_NAME/tokens.txt" ]; then
  echo "ASR 模型目录不完整，重新解包..." >&2
  rm -rf "$CACHE/$ASR_NAME"
  tar -xjf "$CACHE/$ASR_NAME.tar.bz2" -C "$CACHE"
fi

KWS_SRC="$CACHE/$KWS_NAME"
ASR_SRC="$CACHE/$ASR_NAME"

mkdir -p "$ASSETS/kws" "$ASSETS/asr"

# KWS：拿 epoch-12 的那套（体积小、识别够用）
cp -f "$KWS_SRC/encoder-epoch-12-avg-2-chunk-16-left-64.onnx" "$ASSETS/kws/"
cp -f "$KWS_SRC/decoder-epoch-12-avg-2-chunk-16-left-64.onnx" "$ASSETS/kws/"
cp -f "$KWS_SRC/joiner-epoch-12-avg-2-chunk-16-left-64.onnx"  "$ASSETS/kws/"
cp -f "$KWS_SRC/tokens.txt" "$ASSETS/kws/tokens.txt"

# ASR：epoch-99 那套
cp -f "$ASR_SRC/encoder-epoch-99-avg-1.onnx" "$ASSETS/asr/"
cp -f "$ASR_SRC/decoder-epoch-99-avg-1.onnx" "$ASSETS/asr/"
cp -f "$ASR_SRC/joiner-epoch-99-avg-1.onnx"  "$ASSETS/asr/"
cp -f "$ASR_SRC/tokens.txt" "$ASSETS/asr/tokens.txt"

echo "模型就位："
ls -lh "$ASSETS/kws" "$ASSETS/asr"
