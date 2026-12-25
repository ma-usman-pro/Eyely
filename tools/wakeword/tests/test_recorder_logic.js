// Node tests for pure recorder logic extracted from record.html. Synthetic samples only.
const fs=require("fs"),path=require("path"),assert=require("assert");
const html=fs.readFileSync(path.join(__dirname,"..","record.html"),"utf8");
const script=html.match(/<script>([\s\S]*)<\/script>/)[1];
const m={exports:{}};const fn=new Function("module","exports",script);fn(m,m.exports);
const L=m.exports;let passed=0;
function check(name,fn2){return Promise.resolve().then(fn2).then(()=>{passed++;console.log("PASS",name);});}
(async()=>{
  const tone=Float32Array.from({length:8000},(_,i)=>0.3*Math.sin(2*Math.PI*220*i/16000));
  await check("positive valid",()=>assert.strictEqual(L.validateRecording(tone,16000).valid,true));
  await check("silence rejected",()=>assert.strictEqual(L.validateRecording(new Float32Array(8000),16000).valid,false));
  await check("clipping rejected",()=>assert.strictEqual(L.validateRecording(new Float32Array(8000).fill(1),16000).valid,false));
  await check("duration rejected",()=>assert.strictEqual(L.validateRecording(tone.slice(0,100),16000).valid,false));
  await check("sample rate rejected",()=>assert.strictEqual(L.validateRecording(tone,48000).valid,false));
  await check("wav header 16k mono",()=>{const b=new DataView(L.encodeWav(tone));
    assert.strictEqual(b.getUint32(24,true),16000);assert.strictEqual(b.getUint16(22,true),1);
    assert.strictEqual(String.fromCharCode(b.getUint8(0),b.getUint8(1),b.getUint8(2),b.getUint8(3)),"RIFF");});
  await check("resample 48k to 16k",()=>assert.strictEqual(L.resampleTo16k(new Float32Array(48000),48000).length,16000));
  const hash=await L.sha256Hex(L.encodeWav(tone));
  await check("sha256 hex",()=>assert.match(hash,/^[0-9a-f]{64}$/));
  const entry=L.buildManifestEntry({file:"a.wav",speaker_id:"speaker01",phrase:"daily really",category:"negative",distance:"1m",volume:"normal",consent:true,timestamp:"2026-12-20T00:00:00Z",sha256:hash,duration_seconds:0.5});
  await check("manifest metadata",()=>{assert.strictEqual(entry.phrase,"daily really");assert.strictEqual(entry.sample_rate,16000);});
  await check("consent required",()=>assert.throws(()=>L.buildManifestEntry({...entry,consent:false})));
  await check("duplicate detected",()=>assert.strictEqual(L.isDuplicate(hash,[entry]),true));
  await check("delete entry",()=>assert.strictEqual(L.deleteEntry([entry],hash).length,0));
  await check("withdraw entries",()=>assert.strictEqual(L.withdrawEntries([entry],"speaker01").length,0));
  await check("split defaults training",()=>assert.strictEqual(entry.split,"training"));
  await check("evaluation split kept",()=>assert.strictEqual(L.buildManifestEntry({...entry,split:"evaluation"}).split,"evaluation"));
  await check("bad split rejected",()=>assert.throws(()=>L.buildManifestEntry({...entry,split:"test"})));
  console.log("TOTAL PASS",passed);
})().catch(e=>{console.error(e);process.exit(1);});
