"""Synthetic tests for streaming helpers. No real audio, no model."""
import sys, pathlib, hashlib
sys.path.insert(0, str(pathlib.Path(__file__).parent.parent))
from streaming import rolling_starts, slice_window, gate_triggers, verify_model_sha256, THRESHOLDS

def test_rolling_starts():
    assert rolling_starts(0) == []
    assert rolling_starts(24000) == [0, 8000, 16000]
    assert rolling_starts(16000) == [0, 8000]

def test_window_overlap_and_padding():
    x = list(range(16000))
    w, padded = slice_window(x, 8000)
    assert len(w) == 24000 and padded == 16000 and w[:3] == [8000, 8001, 8002]
    w2, p2 = slice_window(x, 0)
    assert p2 == 8000 and w2[16000:] == [0.0] * 8000

def test_cooldown_gating():
    scores = [0.9, 0.9, 0.9, 0.9, 0.9]
    starts = [0.0, 0.5, 1.0, 1.5, 2.0]
    trig, supp = gate_triggers(scores, starts, 0.70, cooldown=2.0)
    assert trig == [0, 4] and supp == 3

def test_threshold_boundary():
    trig, _ = gate_triggers([0.6999, 0.70], [0.0, 5.0], 0.70)
    assert trig == [1]
    assert THRESHOLDS == [0.65, 0.70, 0.75, 0.80, 0.90]

def test_model_checksum(tmp):
    p = pathlib.Path(tmp) / "m.bin"; p.write_bytes(b"eyely")
    assert verify_model_sha256(p, hashlib.sha256(b"eyely").hexdigest())
    assert not verify_model_sha256(p, "0" * 64)
