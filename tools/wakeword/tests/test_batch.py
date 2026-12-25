import json, math, struct, sys, wave, pathlib
sys.path.insert(0,str(pathlib.Path(__file__).parent.parent))
from batch_import import validate_batch, markdown_table
from dataset import sha256_file
def make_wav(path,peak=8000):
    with wave.open(str(path),"wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000)
        w.writeframes(struct.pack("<%dh"%16000,*[int(peak*math.sin(i/10)) for i in range(16000)]))
def test_batch_missing_and_present(tmp):
    make_wav(tmp/"a.wav")
    entries=[{"file":"a.wav","speaker_id":"speaker01","phrase":"Eyely","category":"positive","consent":True,"sha256":sha256_file(tmp/"a.wav"),"sample_rate":16000,"channels":1,"duration_seconds":1.0},
             {"file":"b.wav","speaker_id":"speaker01","phrase":"Eyely","category":"positive","consent":True,"sha256":"x"*64,"sample_rate":16000,"channels":1,"duration_seconds":1.0}]
    (tmp/"m.json").write_text(json.dumps(entries))
    rep=validate_batch(tmp/"m.json",tmp)
    assert rep["summary"]["accepted"]==1 and rep["summary"]["needs_review"]==1
    assert "missing WAV file" in markdown_table(rep)
def test_batch_duplicate_and_consent(tmp):
    make_wav(tmp/"a.wav"); sha=sha256_file(tmp/"a.wav")
    e={"file":"a.wav","speaker_id":"speaker01","phrase":"Eyely","category":"positive","consent":False,"sha256":sha}
    (tmp/"m.json").write_text(json.dumps([e,dict(e)]))
    rep=validate_batch(tmp/"m.json",tmp)
    assert rep["summary"]["rejected"]==2
def test_batch_split_separation(tmp):
    make_wav(tmp/"a.wav"); sha=sha256_file(tmp/"a.wav")
    base={"file":"a.wav","speaker_id":"speaker01","phrase":"Eyely","category":"positive","consent":True,"sha256":sha,"sample_rate":16000,"channels":1,"duration_seconds":1.0}
    (tmp/"m.json").write_text(json.dumps([dict(base,split="training"),dict(base,split="evaluation")]))
    rep=validate_batch(tmp/"m.json",tmp)
    assert rep["summary"]["training"]==1 and rep["summary"]["evaluation"]==1
    assert any("same recording in training and evaluation" in r for r in rep["recordings"][1]["reasons"])
    assert rep["recordings"][1]["result"]=="Rejected"
def test_batch_bad_split(tmp):
    make_wav(tmp/"a.wav")
    e={"file":"a.wav","speaker_id":"speaker01","phrase":"daily","category":"negative","consent":True,"split":"test","sha256":sha256_file(tmp/"a.wav")}
    (tmp/"m.json").write_text(json.dumps([e]))
    rep=validate_batch(tmp/"m.json",tmp)
    assert rep["summary"]["rejected"]==1
