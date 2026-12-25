"""Pure streaming helpers for Stage 3.3.7. No model code here."""
import hashlib

WINDOW_SAMPLES = 24000  # 1.5 s at 16 kHz
STEP_SAMPLES = 8000     # 0.5 s
THRESHOLDS = [0.65, 0.70, 0.75, 0.80, 0.90]
COOLDOWN_SECONDS = 2.0
MODEL_SHA256 = "08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424"

def rolling_starts(num_samples, window=WINDOW_SAMPLES, step=STEP_SAMPLES):
    if num_samples <= 0:
        return []
    starts, s = [], 0
    while s < num_samples:
        starts.append(s)
        s += step
    return starts

def slice_window(samples, start, window=WINDOW_SAMPLES):
    """Return (window_list, padded_count). Zero pads past the end, never wraps."""
    seg = list(samples[start:start + window])
    padded = window - len(seg)
    return seg + [0.0] * padded, padded

def gate_triggers(scores, starts_seconds, threshold, cooldown=COOLDOWN_SECONDS):
    """Return (trigger_indices, suppressed_count). First crossing triggers,
    later crossings inside cooldown of last trigger are suppressed repeats."""
    triggers, suppressed, last = [], 0, None
    for i, (score, t) in enumerate(zip(scores, starts_seconds)):
        if score >= threshold:
            if last is None or t - last >= cooldown:
                triggers.append(i); last = t
            else:
                suppressed += 1
    return triggers, suppressed

def verify_model_sha256(path, expected=MODEL_SHA256):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest() == expected
