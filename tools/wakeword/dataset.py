"""Eyely wake word dataset tools. Python standard library only.

No training data is bundled. Synthetic WAV files in tests are fixtures only.
"""
import hashlib, json, math, random, struct, wave
from pathlib import Path

LABELS={"positive","negative"}
TARGET_RATE=16000

def sha256_file(path):
    h=hashlib.sha256()
    with open(path,"rb") as f:
        for chunk in iter(lambda:f.read(65536),b""): h.update(chunk)
    return h.hexdigest()

def read_wav(path):
    with wave.open(str(path),"rb") as w:
        info={"channels":w.getnchannels(),"sample_width":w.getsampwidth(),"sample_rate":w.getframerate(),"frames":w.getnframes()}
        raw=w.readframes(info["frames"])
    if info["sample_width"]!=2: raise ValueError("only 16-bit PCM WAV supported")
    samples=list(struct.unpack("<%dh"%(len(raw)//2),raw))
    return info,samples

def validate_wav(path,min_seconds=0.2,max_seconds=10.0,silence_peak=200):
    info,samples=read_wav(path)
    duration=info["frames"]/info["sample_rate"] if info["sample_rate"] else 0
    peak=max((abs(s) for s in samples),default=0)
    rms=math.sqrt(sum(s*s for s in samples)/len(samples)) if samples else 0.0
    errors=[]
    if info["channels"] not in (1,2): errors.append("channels must be 1 or 2")
    if not (min_seconds<=duration<=max_seconds): errors.append("duration out of range")
    if peak<silence_peak: errors.append("near silence")
    return {**info,"duration_seconds":duration,"peak":peak,"rms":rms,"is_silent":peak<silence_peak,"valid":not errors,"errors":errors}

def to_mono(samples,channels):
    if channels==1: return list(samples)
    return [int((samples[i]+samples[i+1])/2) for i in range(0,len(samples)-1,2)]

def resample_linear(samples,src_rate,dst_rate=TARGET_RATE):
    if src_rate==dst_rate: return list(samples)
    if not samples: return []
    out_len=max(1,int(round(len(samples)*dst_rate/src_rate)))
    out=[]
    for i in range(out_len):
        pos=i*src_rate/dst_rate; lo=int(pos); hi=min(lo+1,len(samples)-1); frac=pos-lo
        out.append(int(samples[lo]*(1-frac)+samples[hi]*frac))
    return out

def convert_wav(in_path,out_path):
    info,samples=read_wav(in_path)
    mono=to_mono(samples,info["channels"])
    converted=resample_linear(mono,info["sample_rate"])
    Path(out_path).parent.mkdir(parents=True,exist_ok=True)
    with wave.open(str(out_path),"wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(TARGET_RATE)
        w.writeframes(struct.pack("<%dh"%len(converted),*converted))
    return validate_wav(out_path)

def validate_label(label):
    if label not in LABELS: raise ValueError("label must be positive or negative")
    return label

def manifest_entry(path,speaker_id,label,consent,phrase=None,distance=None,volume=None,timestamp=None):
    validate_label(label)
    if not speaker_id: raise ValueError("speaker_id required")
    if consent is not True: raise ValueError("consent must be True")
    v=validate_wav(path)
    entry={"path":str(path),"speaker_id":speaker_id,"label":label,"category":label,"consent":True,"sha256":sha256_file(path),"sample_rate":v["sample_rate"],"channels":v["channels"],"duration_seconds":v["duration_seconds"],"valid":v["valid"]}
    if phrase is not None: entry["phrase"]=phrase
    if distance is not None: entry["distance"]=distance
    if volume is not None: entry["volume"]=volume
    if timestamp is not None: entry["timestamp"]=timestamp
    return entry

def write_manifest(entries,out_path):
    with open(out_path,"w",encoding="utf-8") as f:
        for e in entries: f.write(json.dumps(e,sort_keys=True)+"\n")

def read_manifest(path):
    return [json.loads(line) for line in Path(path).read_text(encoding="utf-8").splitlines() if line.strip()]

def find_duplicates(entries):
    seen={}; dup=[]
    for e in entries:
        if e["sha256"] in seen: dup.append(e["path"])
        else: seen[e["sha256"]]=e["path"]
    return dup

def split_speakers(speakers,seed=32,train=0.7,validation=0.15):
    items=sorted(set(speakers)); random.Random(seed).shuffle(items)
    n=len(items); a=int(round(n*train)); b=a+int(round(n*validation))
    if n>=3:
        a=max(1,min(a,n-2)); b=max(a+1,min(b,n-1))
    return {"train":items[:a],"validation":items[a:b],"test":items[b:]}

def assign_splits(entries,seed=32):
    splits=split_speakers([e["speaker_id"] for e in entries],seed=seed)
    owner={s:name for name,ss in splits.items() for s in ss}
    return [{**e,"split":owner[e["speaker_id"]]} for e in entries]

def check_integrity(entries,base_dir=None):
    problems=[]
    for e in entries:
        p=Path(e["path"])
        if base_dir and not p.is_absolute(): p=Path(base_dir)/p
        if not p.exists(): problems.append(f"missing {e['path']}"); continue
        if sha256_file(p)!=e.get("sha256"): problems.append(f"checksum mismatch {e['path']}")
        if e.get("label") not in LABELS: problems.append(f"bad label {e['path']}")
        if e.get("consent") is not True: problems.append(f"no consent {e['path']}")
    problems += [f"duplicate {p}" for p in find_duplicates(entries)]
    speakers={}
    for e in entries:
        if "split" in e:
            if e["speaker_id"] in speakers and speakers[e["speaker_id"]]!=e["split"]:
                problems.append(f"speaker leakage {e['speaker_id']}")
            speakers[e["speaker_id"]]=e["split"]
    return problems

def validate_training_config(cfg):
    required={"wake_word":"Eyely","sample_rate":16000,"chunk_samples":1280,"classifier_window":16}
    errors=[f"{k} must be {v}" for k,v in required.items() if cfg.get(k)!=v]
    if not (0<cfg.get("threshold",0)<1): errors.append("threshold must be between 0 and 1")
    splits=cfg.get("splits",{})
    if abs(sum(splits.values())-1.0)>1e-6: errors.append("splits must sum to 1")
    if cfg.get("split_by")!="speaker": errors.append("split_by must be speaker")
    return errors
