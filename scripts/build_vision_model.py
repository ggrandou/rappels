#!/usr/bin/env python3
"""Builds the on-device image recognition assets from TinyCLIP (MIT, Microsoft).

Only the image encoder ships with the app (ONNX, 8-bit weights). The text side is computed here once:
one embedding per prompt of vision_prompts.json, so the phone only compares vectors.

Run from the repository root (downloads about 100 MB from Hugging Face):
  uv run --index https://download.pytorch.org/whl/cpu --index-strategy unsafe-best-match \
      --with torch --with transformers --with onnx --with onnxruntime --with onnxscript --with huggingface_hub \
      python -I scripts/build_vision_model.py
"""
import json
import struct
import tempfile
from pathlib import Path

import torch
from huggingface_hub import snapshot_download
from onnxruntime.quantization import QuantType, quantize_dynamic
from onnxruntime.quantization.shape_inference import quant_pre_process
from transformers import CLIPModel, CLIPTokenizerFast

MODEL = "wkcn/TinyCLIP-ViT-40M-32-Text-19M-LAION400M"
REVISION = "95ec8197b3f2fe7f747865c61ca556cf0768b2f7"
ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "android/app/src/main/assets/vision"


class ImageEncoder(torch.nn.Module):
    def __init__(self, clip):
        super().__init__()
        self.vision, self.projection = clip.vision_model, clip.visual_projection

    def forward(self, pixels):
        x = self.projection(self.vision(pixel_values=pixels).pooler_output)
        return x / x.norm(dim=-1, keepdim=True)


def main():
    prompts = json.loads((ROOT / "scripts/vision_prompts.json").read_text())
    with tempfile.TemporaryDirectory() as tmp:
        src = snapshot_download(MODEL, revision=REVISION, local_dir=f"{tmp}/model",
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
    for f in sorted(OUT.iterdir()):
        print(f.name, f.stat().st_size)


if __name__ == "__main__":
    main()
