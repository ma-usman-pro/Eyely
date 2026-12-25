import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
from evaluate import metrics, split_speakers
def test_metrics():
    m = metrics(90, 10, 2, 4.0)
    assert m["true_positive_rate"] == 0.9
    assert m["false_accepts_per_hour"] == 0.5
def test_splits_disjoint():
    s = split_speakers([f"s{i}" for i in range(20)])
    assert not (set(s["train"]) & set(s["test"]))
    assert sum(len(v) for v in s.values()) == 20
