"""Generate the Eyely few-shot reference embedding from enrolled positives.

Reads the private dataset manifest, verifies every recording hash, embeds the
positive recordings with the checksum verified EfficientWord-Net style ONNX
model, and writes the mean L2 normalised reference as plain text floats.
The reference is derived from the user's voice: keep it private, never ship
it in backups or repositories.

Usage:
  python3 make_reference.py --model /path/resnet_50_arc_qint8.onnx \
      --out dataset/eyely_reference.txt
"""
import argparse, hashlib, json, math, wave
from pathlib import Path

import numpy as np
import onnxruntime as ort

MODEL_SHA256 = "08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424"
ROOT = Path(__file__).resolve().parent


def audio(path):
    with wave.open(str(path)) as w:
        assert w.getframerate() == 16000 and w.getnchannels() == 1
        raw = w.readframes(w.getnframes())
    return np.frombuffer(raw, dtype=np.int16).astype(np.float64) / 32768.0


def window(x):
    # Centre 1.5 s on the energy centroid, deterministic. Enrollment only;
    # live detection uses rolling windows with no centring.
    e = x * x
    c = int((np.arange(len(x)) * e).sum() / max(e.sum(), 1e-12))
    start = min(max(c - 12000, 0), max(len(x) - 24000, 0))
    y = x[start:start + 24000]
    return np.pad(y, (0, 24000 - len(y)))


def logfbank(sig):
    # Matches Kotlin LogMelFrontend: winlen 0.025, step 0.01, 64 filters,
    # nfft 512, pre-emphasis 0.0, rectangular window, 149 by 64 output.
    frame_len, step = 400, 160
    num = 1 + int(math.ceil((len(sig) - frame_len) / step))
    pad = (num - 1) * step + frame_len - len(sig)
    sig = np.concatenate([sig, np.zeros(pad)])
    frames = np.lib.stride_tricks.as_strided(
        sig, shape=(num, frame_len),
        strides=(sig.strides[0] * step, sig.strides[0]))
    pspec = 1.0 / 512 * np.square(np.abs(np.fft.rfft(frames, 512)))

    def hz2mel(h):
        return 2595 * np.log10(1 + h / 700.0)

    def mel2hz(m):
        return 700 * (10 ** (m / 2595.0) - 1)

    bins = np.floor(513 * mel2hz(np.linspace(hz2mel(0), hz2mel(8000), 66)) / 16000)
    fb = np.zeros([64, 257])
    for j in range(64):
        for i in range(int(bins[j]), int(bins[j + 1])):
            fb[j, i] = (i - bins[j]) / (bins[j + 1] - bins[j])
        for i in range(int(bins[j + 1]), int(bins[j + 2])):
            fb[j, i] = (bins[j + 2] - i) / (bins[j + 2] - bins[j + 1])
    feat = np.dot(pspec, fb.T)
    feat = np.where(feat == 0, np.finfo(float).eps, feat)
    return np.log(feat)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--out", default=str(ROOT / "dataset" / "eyely_reference.txt"))
    ap.add_argument("--manifest", default=str(ROOT / "dataset" / "manifest.jsonl"))
    args = ap.parse_args()

    digest = hashlib.sha256(Path(args.model).read_bytes()).hexdigest()
    assert digest == MODEL_SHA256, f"model checksum mismatch: {digest}"

    rows = [json.loads(line) for line in open(args.manifest)]
    positives = [r for r in rows if r["category"] == "positive"]
    assert positives, "no positive recordings in manifest"

    sess = ort.InferenceSession(args.model, providers=["CPUExecutionProvider"])
    embs = []
    for r in positives:
        path = ROOT / r["path"]
        assert hashlib.sha256(path.read_bytes()).hexdigest() == r["sha256"], r["file"]
        feat = logfbank(window(audio(path)))
        assert feat.shape == (149, 64), feat.shape
        out = sess.run(None, {"input": feat.astype(np.float32)[None, None]})[0][0]
        embs.append(out / np.linalg.norm(out))

    ref = np.mean(embs, axis=0)
    ref = ref / np.linalg.norm(ref)
    assert ref.shape == (2048,)
    Path(args.out).write_text("\n".join(f"{v:.8f}" for v in ref) + "\n")
    print(f"reference from {len(positives)} positives, dim {ref.shape[0]}, "
          f"norm {np.linalg.norm(ref):.6f}, written to {args.out}")


if __name__ == "__main__":
    main()
