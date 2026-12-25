"""Wake word evaluation calculations. No model or metrics are bundled."""
import statistics
def metrics(tp,fn,fp,negative_hours,tn=None):
    pos=tp+fn
    out={"true_positive_rate":tp/pos if pos else None,"false_rejection_rate":fn/pos if pos else None,"false_accepts_per_hour":fp/negative_hours if negative_hours else None,"false_acceptance_rate":None}
    if tn is not None and (fp+tn): out["false_acceptance_rate"]=fp/(fp+tn)
    return out
def latency_summary(values_ms):
    if not values_ms: return {"count":0,"mean_ms":None,"median_ms":None,"p95_ms":None,"max_ms":None}
    s=sorted(values_ms); idx=min(len(s)-1,int(round(0.95*(len(s)-1))))
    return {"count":len(s),"mean_ms":statistics.mean(s),"median_ms":statistics.median(s),"p95_ms":s[idx],"max_ms":max(s)}
def split_speakers(speakers,seed=31):
    from dataset import split_speakers as split
    return split(speakers,seed=seed)
if __name__=="__main__": print(metrics(90,10,2,4.0,tn=998))
