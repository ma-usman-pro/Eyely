"""Batch import Eyely recorder manifest plus WAVs. Local only, originals unchanged."""
import argparse, json, pathlib, sys
sys.path.insert(0,str(pathlib.Path(__file__).parent))
from dataset import validate_wav, sha256_file
from import_recording import withdraw_consent

def load_recorder_manifest(path):
    data=json.loads(pathlib.Path(path).read_text(encoding="utf-8"))
    if isinstance(data,dict): data=data.get("recordings",[])
    if not isinstance(data,list): raise ValueError("manifest must be a JSON list")
    return data

def validate_batch(manifest_path, wav_dir):
    entries=load_recorder_manifest(manifest_path); wav_dir=pathlib.Path(wav_dir)
    seen={}; rows=[]
    for i,e in enumerate(entries,1):
        name=e.get("file") or pathlib.Path(e.get("path","")).name
        row={"id":i,"file":name,"speaker_id":e.get("speaker_id"),"phrase":e.get("phrase"),
             "category":e.get("category") or e.get("label"),"duration_seconds":e.get("duration_seconds"),
             "sample_rate":e.get("sample_rate"),"channels":e.get("channels"),
             "distance":e.get("distance"),"volume":e.get("volume"),"split":e.get("split") or "training","consent":e.get("consent"),
             "duplicate":False,"quality":"unknown","result":"Needs review","reasons":[]}
        if e.get("consent") is not True: row["reasons"].append("consent missing")
        if row["category"] not in ("positive","negative"): row["reasons"].append("bad category")
        if row["category"]=="positive" and (e.get("phrase") or "").lower()!="eyely":
            row["reasons"].append("positive phrase is not Eyely")
        if row["split"] not in ("training","evaluation"): row["reasons"].append("bad split")
        sha=e.get("sha256")
        if sha and sha in seen:
            row["duplicate"]=True; row["reasons"].append("duplicate sha256 in manifest")
            if seen[sha][1]!=row["split"]: row["reasons"].append("same recording in training and evaluation")
        if sha: seen[sha]=(name,row["split"])
        p=wav_dir/name if name else None
        if not p or not p.exists():
            row["reasons"].append("missing WAV file"); rows.append(row); continue
        try:
            v=validate_wav(p)
        except Exception as ex:
            row["result"]="Rejected"; row["reasons"].append("invalid WAV: "+str(ex)); rows.append(row); continue
        row.update({"duration_seconds":v["duration_seconds"],"sample_rate":v["sample_rate"],
                    "channels":v["channels"],"peak":v["peak"],"rms":round(v["rms"],2)})
        if v["sample_width"]!=2: row["reasons"].append("not 16-bit PCM")
        if v["sample_rate"]!=16000: row["reasons"].append("sample rate is not 16000")
        if v["channels"]!=1: row["reasons"].append("not mono")
        if v["is_silent"]: row["reasons"].append("near silence")
        if v["peak"]>=32767: row["reasons"].append("clipping peak")
        row["reasons"]+=v["errors"]
        if sha and sha256_file(p)!=sha: row["reasons"].append("sha256 mismatch with manifest")
        if e.get("sample_rate") not in (None,v["sample_rate"]): row["reasons"].append("manifest sample_rate mismatch")
        if e.get("channels") not in (None,v["channels"]): row["reasons"].append("manifest channels mismatch")
        if e.get("duration_seconds") is not None and abs(e["duration_seconds"]-v["duration_seconds"])>0.05:
            row["reasons"].append("manifest duration mismatch")
        row["quality"]="peak %s rms %s"%(v["peak"],round(v["rms"],2))
        hard=[r for r in row["reasons"] if r not in ("clipping peak",)]
        row["result"]="Rejected" if hard else ("Needs review" if row["reasons"] else "Accepted")
        rows.append(row)
    manifest_files={r["file"] for r in rows}
    extra=sorted(p.name for p in wav_dir.glob("*.wav") if p.name not in manifest_files) if wav_dir.exists() else []
    summary={"manifest_entries":len(rows),
             "accepted":sum(r["result"]=="Accepted" for r in rows),
             "rejected":sum(r["result"]=="Rejected" for r in rows),
             "needs_review":sum(r["result"]=="Needs review" for r in rows),
             "positives":sum(r["category"]=="positive" for r in rows),
             "negatives":sum(r["category"]=="negative" for r in rows),
             "speakers":sorted({r["speaker_id"] for r in rows if r["speaker_id"]}),
             "training":sum(r["split"]=="training" for r in rows),
             "evaluation":sum(r["split"]=="evaluation" for r in rows),
             "extra_wavs_not_in_manifest":extra}
    return {"summary":summary,"recordings":rows}

def markdown_table(report):
    lines=["| ID | Filename | Speaker | Phrase | Category | Split | Duration s | Rate | Channels | Quality | Duplicate | Result | Reasons |",
           "|---|---|---|---|---|---|---|---|---|---|---|---|---|"]
    for r in report["recordings"]:
        lines.append("| %s | %s | %s | %s | %s | %s | %s | %s | %s | %s | %s | %s | %s |"%(
            r["id"],r["file"],r["speaker_id"],r["phrase"],r["category"],r["split"],r["duration_seconds"],
            r["sample_rate"],r["channels"],r["quality"],"yes" if r["duplicate"] else "no",
            r["result"],"; ".join(r["reasons"]) or "none"))
    return "\n".join(lines)

if __name__=="__main__":
    p=argparse.ArgumentParser(); p.add_argument("manifest"); p.add_argument("--wav-dir",default=".")
    p.add_argument("--withdraw-speaker"); p.add_argument("--dataset-manifest",default="dataset/manifest.jsonl")
    a=p.parse_args()
    if a.withdraw_speaker:
        print(json.dumps(withdraw_consent(a.dataset_manifest,a.withdraw_speaker),indent=2))
    else:
        rep=validate_batch(a.manifest,a.wav_dir)
        print(json.dumps(rep["summary"],indent=2)); print(markdown_table(rep))
