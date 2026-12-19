#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成 Sherpa-ONNX KWS 的 keywords.txt（拼音 token 形式）。

关键词文件每行格式：
    <声母 + 韵母 逐个用空格隔开的拼音> @<显示文字>

「大肥鱼」→ d à f éi y ú @大肥鱼
要用 KWS 模型的 tokens.txt 里存在带调韵母，脚本会先校验。
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
ASSETS_KWS = os.path.join(ROOT, "app", "src", "main", "assets", "models", "kws")
CACHE_KWS = os.path.join(
    os.environ.get("MODELS_CACHE", os.path.join(ROOT, ".models-cache")),
    "sherpa-onnx-kws-zipformer-wenetspeech-3.3M-2024-01-01",
)

# 默认只做「大肥鱼」；要改唤醒词就改这里，或者在环境变量里给 KWS_EXTRA
KEYWORDS = [
    ("d à f éi y ú", "大肥鱼"),
]

extra = os.environ.get("KWS_EXTRA", "").strip()
if extra:
    for line in extra.splitlines():
        line = line.strip()
        if not line:
            continue
        if "@" not in line:
            raise SystemExit("KWS_EXTRA 每行要写成: <拼音> @<文字>，例如: d à d i ě @大爹")
        pinyin, word = line.rsplit("@", 1)
        KEYWORDS.append((pinyin.strip(), word.strip()))


def find_tokens():
    for p in (
        os.path.join(ASSETS_KWS, "tokens.txt"),
        os.path.join(CACHE_KWS, "tokens.txt"),
    ):
        if os.path.isfile(p):
            return p
    return None


def main():
    tokens_file = find_tokens()
    if tokens_file is None:
        print("找不到 tokens.txt，先跑 scripts/fetch_models.sh", file=sys.stderr)
        return 1

    tokens = set()
    with open(tokens_file, encoding="utf-8") as f:
        for line in f:
            parts = line.strip().split()
            if parts:
                tokens.add(parts[0])

    out_lines = []
    for pinyin, word in KEYWORDS:
        for tok in pinyin.split():
            if tok not in tokens:
                print("警告：token 表里没有 %s（%s），识别可能不准" % (tok, word), file=sys.stderr)
        out_lines.append("%s @%s" % (pinyin, word))

    os.makedirs(ASSETS_KWS, exist_ok=True)
    out = os.path.join(ASSETS_KWS, "keywords.txt")
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(out_lines) + "\n")
    print("已写入 %s：" % out)
    for l in out_lines:
        print("  " + l)
    return 0


if __name__ == "__main__":
    sys.exit(main())
