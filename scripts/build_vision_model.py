#!/usr/bin/env python3
# /// script
# requires-python = ">=3.12,<3.15"
# dependencies = [
#   "torch==2.15.0+cpu", "transformers==5.25.1", "onnx==1.23.2", "onnxruntime==1.32.0",
#   "onnxscript==0.7.2", "huggingface_hub==2.5.0", "numpy==2.5.5",
# ]
# [[tool.uv.index]]
# name = "pytorch-cpu"
# url = "https://download.pytorch.org/whl/cpu"
# explicit = true
# [tool.uv.sources]
# torch = { index = "pytorch-cpu" }
# ///
"""Builds the on-device image recognition assets from TinyCLIP (MIT, Microsoft).

The result is generated, never committed. The Gradle build runs this script whenever one of its inputs (this
file, its .lock, vision_prompts.json, vision_model.json) or one of the generated files has changed: a same commit
therefore gives the same model.

Only the image encoder ships with the app (ONNX, 8-bit weights). The text side is computed here once:
one embedding per prompt of vision_prompts.json, so the phone only compares vectors.

By hand, from the repository root (needs uv; the network is only needed for what is not cached yet, about
340 MB of model and the Python tools):
  uv run scripts/build_vision_model.py            build the recorded version
  uv run scripts/build_vision_model.py --update   record the version currently published, and build it; commit
                                                  vision_model.json afterwards

The tools above are pinned, and so is their dependency tree (build_vision_model.py.lock).
"""
import argparse
import json
import os
import struct
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
# What is downloaded stays under the build folder, which `clean` removes. To set before huggingface_hub is imported.
os.environ["HF_HOME"] = str(ROOT / "android/app/build/downloads/huggingface")

import torch
from huggingface_hub import HfApi, snapshot_download
from onnxruntime.quantization import QuantType, quantize_dynamic
from onnxruntime.quantization.shape_inference import quant_pre_process
from transformers import CLIPModel, CLIPTokenizerFast

OUT = ROOT / "android/app/build/generated/vision/assets/vision"
# Which model, and which of its versions, to build
VERSION = ROOT / "scripts/vision_model.json"


class ImageEncoder(torch.nn.Module):
    def __init__(self, clip):
        super().__init__()
        self.vision, self.projection = clip.vision_model, clip.visual_projection

    def forward(self, pixels):
        x = self.projection(self.vision(pixel_values=pixels).pooler_output)
        return x / x.norm(dim=-1, keepdim=True)


def main():
    parser = argparse.ArgumentParser(description="Builds the image recognition assets.")
    parser.add_argument("--update", action="store_true", help="use the version currently published, and record it")
    args = parser.parse_args()
    version = json.loads(VERSION.read_text())
    previous = version["revision"]
    if args.update:
        version["revision"] = HfApi().model_info(version["model"]).sha
        print(f"published version: {version['revision']}" + (" (already recorded)" if version["revision"] == previous else ""))
    prompts = json.loads((ROOT / "scripts/vision_prompts.json").read_text())
    with tempfile.TemporaryDirectory() as tmp:
        src = snapshot_download(version["model"], revision=version["revision"],
                                allow_patterns=["*.json", "*.txt", "model.safetensors"])
        clip = CLIPModel.from_pretrained(src, attn_implementation="eager").eval()
        tokenizer = CLIPTokenizerFast.from_pretrained(src)
        OUT.mkdir(parents=True, exist_ok=True)

        full, prepared = f"{tmp}/full.onnx", f"{tmp}/prepared.onnx"
        torch.onnx.export(ImageEncoder(clip), torch.zeros(1, 3, 224, 224), full, input_names=["pixels"],
                          output_names=["embedding"], opset_version=17, dynamo=False)
        quant_pre_process(full, prepared, skip_symbolic_shape=True)
        # MatMul only: quantized convolutions need operators the Android runtime handles poorly
        quantize_dynamic(prepared, OUT / "image_encoder.onnx", weight_type=QuantType.QUInt8,
                         op_types_to_quantize=["MatMul"])

        labels, texts = [], []
        for key, phrases in prompts["icons"].items():
            for p in phrases:
                labels.append(key)
                texts.append(f"a photo of {p}")
        for p in prompts["nothing"]:
            labels.append("")
            texts.append(f"a photo of {p}")
        with torch.no_grad():
            tokens = tokenizer(texts, padding=True, return_tensors="pt")
            emb = clip.text_projection(clip.text_model(**tokens).pooler_output)
            emb = emb / emb.norm(dim=-1, keepdim=True)
        # labels.json: icon key of each row ("" = nothing recognizable) and the similarity scale of the model
        (OUT / "labels.json").write_text(json.dumps(
            {"scale": round(clip.logit_scale.exp().item(), 4), "size": emb.shape[1], "labels": labels}))
        flat = emb.flatten().tolist()
        (OUT / "labels.bin").write_bytes(struct.pack(f"<{len(flat)}f", *flat))
    text = json.dumps(version, indent=2) + "\n"
    if version["revision"] != previous:
        VERSION.write_text(text)
    (OUT / "version.json").write_text(text)  # shown by the app in "Avancé"
    for f in sorted(OUT.iterdir()):
        print(f.name, f.stat().st_size)
    if version["revision"] != previous:
        print("New model version: check the recognition, then commit scripts/vision_model.json.")


if __name__ == "__main__":
    main()
