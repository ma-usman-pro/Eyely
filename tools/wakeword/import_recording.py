"""Import downloaded Eyely recorder WAVs: validate, convert, append manifest.
Usage: python3 import_recording.py file.wav --speaker speaker01 --label positive --consent --manifest dataset/manifest.jsonl --out-dir dataset/audio
"""
import argparse, json, pathlib, sys
sys.path.insert(0,str(pathlib.Path(__file__).parent))
from dataset import validate_wav, convert_wav, manifest_entry, read_manifest, find_duplicates

def import_recording(src,speaker,label,consent,manifest,out_dir,phrase=None,distance=None,volume=None,timestamp=None):
    if consent is not True: raise ValueError("consent required")
    src=pathlib.Path(src); out_dir=pathlib.Path(out_dir); out_dir.mkdir(parents=True,exist_ok=True)
    dest=out_dir/src.name
    if dest.exists(): raise ValueError("destination exists, not overwriting")
    info=convert_wav(src,dest)
    if not info["valid"]:
        dest.unlink(missing_ok=True); raise ValueError("invalid recording: "+", ".join(info["errors"]))
    if info["peak"]>=32767: pass  # clipping noted by recorder, peak alone is not rejection
    entry=manifest_entry(dest,speaker,label,True,phrase=phrase,distance=distance,volume=volume,timestamp=timestamp)
    manifest=pathlib.Path(manifest); manifest.parent.mkdir(parents=True,exist_ok=True)
    existing=read_manifest(manifest) if manifest.exists() else []
    if find_duplicates(existing+[entry]):
        dest.unlink(missing_ok=True); raise ValueError("duplicate recording")
    with open(manifest,"a",encoding="utf-8") as f: f.write(json.dumps(entry,sort_keys=True)+"\n")
    return entry

def delete_recording(manifest,sha256):
    """Delete one recording file and its manifest entry by SHA-256. Returns removed entry."""
    manifest=pathlib.Path(manifest); entries=read_manifest(manifest) if manifest.exists() else []
    removed=[e for e in entries if e.get("sha256")==sha256]
    if not removed: raise ValueError("recording not found")
    for e in removed: pathlib.Path(e["path"]).unlink(missing_ok=True)
    kept=[e for e in entries if e.get("sha256")!=sha256]
    manifest.write_text("".join(json.dumps(e,sort_keys=True)+"\n" for e in kept),encoding="utf-8")
    return removed[0]

def withdraw_consent(manifest,speaker):
    """Consent withdrawal: delete all recordings and manifest entries for a speaker."""
    manifest=pathlib.Path(manifest); entries=read_manifest(manifest) if manifest.exists() else []
    removed=[e for e in entries if e.get("speaker_id")==speaker]
    for e in removed: pathlib.Path(e["path"]).unlink(missing_ok=True)
    kept=[e for e in entries if e.get("speaker_id")!=speaker]
    manifest.parent.mkdir(parents=True,exist_ok=True)
    manifest.write_text("".join(json.dumps(e,sort_keys=True)+"\n" for e in kept),encoding="utf-8")
    return removed

if __name__=="__main__":
    p=argparse.ArgumentParser(); p.add_argument("file",nargs="?"); p.add_argument("--speaker")
    p.add_argument("--label",choices=["positive","negative"]); p.add_argument("--consent",action="store_true")
    p.add_argument("--manifest",default="dataset/manifest.jsonl"); p.add_argument("--out-dir",default="dataset/audio")
    p.add_argument("--phrase"); p.add_argument("--distance"); p.add_argument("--volume"); p.add_argument("--timestamp")
    p.add_argument("--delete-sha"); p.add_argument("--withdraw-speaker")
    a=p.parse_args()
    if a.delete_sha: print(json.dumps(delete_recording(a.manifest,a.delete_sha),indent=2))
    elif a.withdraw_speaker: print(json.dumps(withdraw_consent(a.manifest,a.withdraw_speaker),indent=2))
    else: print(json.dumps(import_recording(a.file,a.speaker,a.label,a.consent,a.manifest,a.out_dir,phrase=a.phrase,distance=a.distance,volume=a.volume,timestamp=a.timestamp),indent=2))
