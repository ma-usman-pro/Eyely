"""Stage 3.3.7 desktop streaming validation. Rolling 1.5 s windows, 0.5 s step,
no energy centroid centring of evaluated audio. Reference embeddings use the
Stage 3.3.6 centred enrollment windows. Run with an ONNX Runtime python.
Model path: EYELY_WAKE_MODEL env or /tmp/eyely336/model.onnx."""
import json, wave, hashlib, math, os, time, sys
import numpy as np, onnxruntime as ort
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from streaming import rolling_starts, slice_window, gate_triggers, THRESHOLDS, verify_model_sha256

root = Path.home() / "workspace/eyely-android/tools/wakeword"
model = os.environ.get("EYELY_WAKE_MODEL", "/tmp/eyely336/model.onnx")
assert verify_model_sha256(model), "model sha256 mismatch"
rows = [json.loads(l) for l in open(root / "dataset/manifest.jsonl")]

def audio(r):
    data = open(root / r["path"], "rb").read()
    assert hashlib.sha256(data).hexdigest() == r["sha256"], r["file"]
    w = wave.open(str(root / r["path"]))
    assert (w.getframerate(), w.getnchannels(), w.getsampwidth()) == (16000, 1, 2)
    return np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float64) / 32768.0

def logfbank(sig):
    frame_len, step = 400, 160
    num = 1 + int(math.ceil((len(sig) - frame_len) / step))
    pad = (num - 1) * step + frame_len - len(sig)
    sig = np.concatenate([sig, np.zeros(pad)])
    frames = np.lib.stride_tricks.as_strided(sig, shape=(num, frame_len),
             strides=(sig.strides[0] * step, sig.strides[0]))
    pspec = 1.0 / 512 * np.square(np.abs(np.fft.rfft(frames, 512)))
    hz2mel = lambda h: 2595 * np.log10(1 + h / 700.)
    mel2hz = lambda m: 700 * (10 ** (m / 2595.) - 1)
    bins = np.floor(513 * mel2hz(np.linspace(hz2mel(0), hz2mel(8000), 66)) / 16000)
    fb = np.zeros([64, 257])
    for j in range(64):
        for i in range(int(bins[j]), int(bins[j+1])): fb[j, i] = (i - bins[j]) / (bins[j+1] - bins[j])
        for i in range(int(bins[j+1]), int(bins[j+2])): fb[j, i] = (bins[j+2] - i) / (bins[j+2] - bins[j+1])
    feat = np.dot(pspec, fb.T); feat = np.where(feat == 0, np.finfo(float).eps, feat)
    return np.log(feat)

sess = ort.InferenceSession(model, providers=["CPUExecutionProvider"])
times = []
stream_times = []
phase = ["enroll"]
def embed(sig):
    t0 = time.perf_counter()
    f = logfbank(sig); assert f.shape == (149, 64) and np.isfinite(f).all()
    out = sess.run(None, {"input": f.astype(np.float32)[None, None]})[0][0]
    dt = time.perf_counter() - t0
    times.append(dt)
    if phase[0] == "stream": stream_times.append(dt)
    return out / np.linalg.norm(out)

def centred(x):  # enrollment only, as Stage 3.3.6
    e = x * x; c = int((np.arange(len(x)) * e).sum() / max(e.sum(), 1e-12))
    start = min(max(c - 12000, 0), max(len(x) - 24000, 0))
    y = x[start:start + 24000]
    return np.pad(y, (0, 24000 - len(y)))

audios = [audio(r) for r in rows]
pos = [i for i, r in enumerate(rows) if r["category"] == "positive"]
neg = [i for i, r in enumerate(rows) if r["category"] == "negative"]
enroll = {i: embed(centred(audios[i])) for i in pos}
def ref(idxs):
    v = np.mean([enroll[i] for i in idxs], axis=0); return v / np.linalg.norm(v)

# streaming embeddings per recording, computed once
phase[0] = "stream"
stream = {}
for i, x in enumerate(audios):
    starts = rolling_starts(len(x))
    embs = [embed(np.array(slice_window(x.tolist(), s)[0])) for s in starts]
    stream[i] = (starts, embs)

def scores_for(i, reference):
    starts, embs = stream[i]
    return starts, [(float(e @ reference) + 1) / 2 for e in embs]

results = {}
for thr in THRESHOLDS:
    det, miss, delays, repeats = 0, [], [], 0
    for i in pos:  # leave-one-out reference, no leakage
        starts, sc = scores_for(i, ref([j for j in pos if j != i]))
        trig, supp = gate_triggers(sc, [s / 16000 for s in starts], thr)
        repeats += supp
        if trig:
            det += 1
            peak = np.max(np.abs(audios[i]))
            onset = int(np.argmax(np.abs(audios[i]) > 0.1 * peak)) / 16000
            delays.append(starts[trig[0]] / 16000 + 1.5 - onset)
        else:
            miss.append((rows[i]["file"], round(max(sc), 4)))
    false_trig, neg_repeats, neg_detail = 0, 0, []
    full = ref(pos)
    for i in neg:
        starts, sc = scores_for(i, full)
        trig, supp = gate_triggers(sc, [s / 16000 for s in starts], thr)
        false_trig += len(trig); neg_repeats += supp
        neg_detail.append((rows[i]["file"], round(max(sc), 4), len(trig)))
    neg_hours = sum(len(audios[i]) for i in neg) / 16000 / 3600
    results[thr] = dict(detected=det, missed=miss, delays=delays, repeats=repeats,
                        false=false_trig, neg_repeats=neg_repeats, neg_detail=neg_detail,
                        false_per_hour=(false_trig / neg_hours if neg_hours else None))

total_windows = sum(len(v[0]) for v in stream.values())
print("windows", total_windows, "embed_calls", len(times), "enroll_calls", len(times)-len(stream_times), "stream_calls", len(stream_times))
print("cpu_ms_streaming_window mean", round(1000*float(np.mean(stream_times)),2), "median", round(1000*float(np.median(stream_times)),2), "max", round(1000*float(np.max(stream_times)),2))
print("cpu_ms_all_embed_calls mean", round(1000*float(np.mean(times)),2), "median", round(1000*float(np.median(times)),2), "max", round(1000*float(np.max(times)),2))
for thr, r in results.items():
    print(f"thr {thr}: pos {r['detected']}/19 miss {len(r['missed'])} repeats_suppressed {r['repeats']} "
          f"false {r['false']} neg_repeats {r['neg_repeats']} false_per_hour_tiny {r['false_per_hour']:.1f} "
          f"delay_mean {np.mean(r['delays']):.2f}s" if r["delays"] else f"thr {thr}: pos 0/19 false {r['false']}")
    print("  missed", r["missed"])
    print("  neg", r["neg_detail"])
for i, r in enumerate(rows):
    reference = ref([j for j in pos if j != i]) if i in pos else ref(pos)
    starts, sc = scores_for(i, reference)
    trig, supp = gate_triggers(sc, [s/16000 for s in starts], 0.70)
    crossings = sum(1 for v in sc if v >= 0.70)
    padded_windows = sum(1 for s in starts if s + 24000 > len(audios[i]))
    print("ROW", r["file"], r["category"], round(len(audios[i])/16000,4), len(starts), padded_windows, crossings, len(trig), supp, round(max(sc),4))
# per recording max streaming score at LOO / full reference
for i in pos:
    _, sc = scores_for(i, ref([j for j in pos if j != i]))
    print("POS", rows[i]["file"], rows[i]["distance"], rows[i]["volume"], "max", round(max(sc), 4), "windows", len(sc))
for i in neg:
    _, sc = scores_for(i, ref(pos))
    print("NEG", rows[i]["file"], "max", round(max(sc), 4), "windows", len(sc))
