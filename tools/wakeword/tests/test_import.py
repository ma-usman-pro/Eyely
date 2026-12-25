import math,pathlib,struct,sys,wave
sys.path.insert(0,str(pathlib.Path(__file__).parent.parent))
from import_recording import import_recording
def make_wav(path,rate=48000):
    frames=[int(8000*math.sin(2*math.pi*220*i/rate)) for i in range(rate//2)]
    with wave.open(str(path),"wb") as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(rate);w.writeframes(struct.pack("<%dh"%len(frames),*frames))
def test_import_converts_and_manifests(tmp):
    src=tmp/"in.wav";make_wav(src)
    e=import_recording(src,"speaker01","positive",True,tmp/"m.jsonl",tmp/"audio")
    assert e["sample_rate"]==16000 and e["valid"] and e["consent"] is True
    assert (tmp/"m.jsonl").exists()
def test_import_requires_consent(tmp):
    src=tmp/"in2.wav";make_wav(src)
    try:
        import_recording(src,"speaker01","positive",False,tmp/"m.jsonl",tmp/"audio");assert False
    except ValueError: pass
def test_import_rejects_duplicate(tmp):
    src=tmp/"in3.wav";make_wav(src)
    import_recording(src,"speaker01","positive",True,tmp/"m.jsonl",tmp/"audio")
    src2=tmp/"in4.wav";make_wav(src2)
    try:
        import_recording(src2,"speaker01","positive",True,tmp/"m.jsonl",tmp/"audio");assert False
    except ValueError: pass

def test_import_manifest_metadata(tmp):
    from dataset import read_manifest
    src=tmp/"meta.wav";make_wav(src)
    e=import_recording(src,"speaker01","negative",True,tmp/"m.jsonl",tmp/"audio",phrase="daily really",distance="1m",volume="normal",timestamp="2026-12-20T00:00:00Z")
    assert e["phrase"]=="daily really" and e["category"]=="negative" and e["distance"]=="1m" and e["volume"]=="normal"
    assert read_manifest(tmp/"m.jsonl")[0]["sha256"]==e["sha256"]
def test_delete_recording(tmp):
    from import_recording import delete_recording
    from dataset import read_manifest
    src=tmp/"del.wav";make_wav(src)
    e=import_recording(src,"speaker01","positive",True,tmp/"m.jsonl",tmp/"audio")
    removed=delete_recording(tmp/"m.jsonl",e["sha256"])
    assert removed["sha256"]==e["sha256"] and read_manifest(tmp/"m.jsonl")==[]
    assert not pathlib.Path(e["path"]).exists()
def test_withdraw_consent(tmp):
    from import_recording import withdraw_consent
    from dataset import read_manifest
    src=tmp/"w1.wav";make_wav(src)
    e=import_recording(src,"speaker01","positive",True,tmp/"m.jsonl",tmp/"audio")
    removed=withdraw_consent(tmp/"m.jsonl","speaker01")
    assert len(removed)==1 and read_manifest(tmp/"m.jsonl")==[]
    assert not pathlib.Path(e["path"]).exists()
def test_import_rejects_silence(tmp):
    src=tmp/"silent.wav"
    with wave.open(str(src),"wb") as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(16000);w.writeframes(struct.pack("<8000h",*([0]*8000)))
    try:
        import_recording(src,"speaker01","positive",True,tmp/"m.jsonl",tmp/"audio");assert False
    except ValueError: pass
