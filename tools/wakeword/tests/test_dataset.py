import json, math, struct, sys, pathlib, wave
sys.path.insert(0,str(pathlib.Path(__file__).parents[1]))
from dataset import *
from evaluate import metrics, latency_summary
# Synthetic WAV fixtures only. Not training data, not human speech.
def make_wav(path,rate=16000,channels=1,seconds=0.5,amp=8000):
    frames=int(rate*seconds); samples=[]
    for i in range(frames):
        v=int(amp*math.sin(2*math.pi*220*i/rate)); samples += [v]*channels
    with wave.open(str(path),"wb") as w:
        w.setnchannels(channels); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes(struct.pack("<%dh"%len(samples),*samples))
def test_validate_and_convert(tmp_path):
    src=tmp_path/"a.wav"; make_wav(src,rate=8000,channels=2)
    v=validate_wav(src); assert v["valid"] and v["channels"]==2
    out=tmp_path/"b.wav"; c=convert_wav(src,out)
    assert c["sample_rate"]==16000 and c["channels"]==1 and abs(c["duration_seconds"]-0.5)<0.01
def test_silence_rejected(tmp_path):
    src=tmp_path/"s.wav"; make_wav(src,amp=0)
    assert validate_wav(src)["is_silent"] and not validate_wav(src)["valid"]
def test_manifest_duplicates_integrity(tmp_path):
    a=tmp_path/"a.wav"; b=tmp_path/"b.wav"; make_wav(a); make_wav(b)
    entries=[manifest_entry(a,"sp1","positive",True),manifest_entry(b,"sp2","negative",True)]
    assert find_duplicates(entries)==[str(b)]
    m=tmp_path/"manifest.jsonl"; write_manifest(entries,m)
    assert len(read_manifest(m))==2
    assert any("duplicate" in p for p in check_integrity(entries))
def test_consent_and_label_required(tmp_path):
    a=tmp_path/"a.wav"; make_wav(a)
    for args in [(a,"sp1","positive",False),(a,"sp1","maybe",True)]:
        try: manifest_entry(*args); assert False
        except ValueError: pass
def test_speaker_splits_disjoint():
    s=split_speakers([f"s{i}" for i in range(20)],seed=32)
    assert sum(len(v) for v in s.values())==20
    assert not (set(s["train"])&set(s["test"]))
    assert all(s[k] for k in s)
def test_config_and_metrics():
    cfg=json.loads((pathlib.Path(__file__).parents[1]/"config.json").read_text())
    assert validate_training_config(cfg)==[]
    m=metrics(90,10,2,4.0,tn=998)
    assert m["true_positive_rate"]==0.9 and m["false_rejection_rate"]==0.1
    assert m["false_accepts_per_hour"]==0.5 and abs(m["false_acceptance_rate"]-0.002)<1e-9
    lat=latency_summary([100,200,300]); assert lat["median_ms"]==200 and lat["max_ms"]==300
