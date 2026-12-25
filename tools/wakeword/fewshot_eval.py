import json, wave, hashlib, math
import numpy as np, onnxruntime as ort
from pathlib import Path
root=Path.home()/"workspace/eyely-android/tools/wakeword"
rows=[json.loads(l) for l in open(root/"dataset/manifest.jsonl")]
def audio(r):
    w=wave.open(str(root/r["path"])); raw=w.readframes(w.getnframes())
    x=np.frombuffer(raw,dtype=np.int16).astype(np.float64)/32768.0
    assert hashlib.sha256(open(root/r["path"],"rb").read()).hexdigest()==r["sha256"]
    return x
def window(x):
    # center 1.5s on energy centroid, deterministic
    e=x*x; c=int((np.arange(len(x))*e).sum()/max(e.sum(),1e-12))
    start=min(max(c-12000,0),max(len(x)-24000,0))
    y=x[start:start+24000]
    return np.pad(y,(0,24000-len(y)))
def logfbank(sig):
    # python_speech_features compatible: winlen .025 step .01 nfilt64 nfft512 preemph0 rectangular
    frame_len,step=400,160
    num=1+int(math.ceil((len(sig)-frame_len)/step))
    pad=(num-1)*step+frame_len-len(sig)
    sig=np.concatenate([sig,np.zeros(pad)])
    frames=np.lib.stride_tricks.as_strided(sig,shape=(num,frame_len),strides=(sig.strides[0]*step,sig.strides[0]))
    pspec=1.0/512*np.square(np.abs(np.fft.rfft(frames,512)))
    def hz2mel(h): return 2595*np.log10(1+h/700.)
    def mel2hz(m): return 700*(10**(m/2595.)-1)
    bins=np.floor(513*mel2hz(np.linspace(hz2mel(0),hz2mel(8000),66))/16000)
    fb=np.zeros([64,257])
    for j in range(64):
        for i in range(int(bins[j]),int(bins[j+1])): fb[j,i]=(i-bins[j])/(bins[j+1]-bins[j])
        for i in range(int(bins[j+1]),int(bins[j+2])): fb[j,i]=(bins[j+2]-i)/(bins[j+2]-bins[j+1])
    feat=np.dot(pspec,fb.T); feat=np.where(feat==0,np.finfo(float).eps,feat)
    return np.log(feat)
sess=ort.InferenceSession('/tmp/eyely336/model.onnx',providers=['CPUExecutionProvider'])
embs=[]
for r in rows:
    f=logfbank(window(audio(r))); assert f.shape==(149,64),f.shape
    out=sess.run(None,{'input':f.astype(np.float32)[None,None]})[0][0]
    embs.append(out/np.linalg.norm(out))
embs=np.array(embs); pos=[i for i,r in enumerate(rows) if r['category']=='positive']; neg=[i for i,r in enumerate(rows) if r['category']=='negative']
def ref(idxs):
    v=embs[idxs].mean(0); return v/np.linalg.norm(v)
print("LOO positives confidence=(cos+1)/2")
scores=[]
for i in pos:
    s=(float(embs[i]@ref([j for j in pos if j!=i]))+1)/2; scores.append(s); print(rows[i]['file'],round(s,4))
print("pos min",round(min(scores),4),"mean",round(float(np.mean(scores)),4),"max",round(max(scores),4))
full=ref(pos); ns=[]
for i in neg:
    s=(float(embs[i]@full)+1)/2; ns.append(s); print("NEG",rows[i]['file'],round(s,4))
print("neg min",round(min(ns),4),"mean",round(float(np.mean(ns)),4),"max",round(max(ns),4))
for t in [0.7,0.8,0.85,0.9]:
    print("thr",t,"pos pass",sum(s>=t for s in scores),"/19 neg pass",sum(s>=t for s in ns),"/5")
