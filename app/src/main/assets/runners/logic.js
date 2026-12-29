/* Tuning rules. No screen code, so it can be tested on its own. */
const DEFAULTS={driver:"turnip27.0.0",resolution:"1280x720",fps:30,preset:"INTERMEDIATE",dxvk:"2.3.1",bigCores:true,fastMemory:false,forceVulkan:false,hud:true,sharpen:false,frameGen:false,lowLatency:false,threads:false,extraArgs:""};
const PROFILES=[
 {name:"Battery",about:"540p sharpened, 30 FPS cap",set:{resolution:"960x540",sharpen:true,fps:30,preset:"PERFORMANCE",bigCores:false,fastMemory:false,frameGen:false,lowLatency:false}},
 {name:"Balanced",about:"720p, 30 FPS cap. Start here",set:{resolution:"1280x720",sharpen:false,fps:30,preset:"INTERMEDIATE",bigCores:true,fastMemory:false,frameGen:false,lowLatency:false}},
 {name:"Performance",about:"720p, no cap, faster CPU mode",set:{resolution:"1280x720",sharpen:false,fps:0,preset:"PERFORMANCE",bigCores:true,fastMemory:false,frameGen:false,lowLatency:true}},
 {name:"Max FPS",about:"540p sharpened, every speed setting. May crash",set:{resolution:"960x540",sharpen:true,fps:0,preset:"EXTREME",bigCores:true,fastMemory:true,frameGen:false,lowLatency:true}},
 {name:"Smooth",about:"30 FPS shown as 60 with generated frames. Adds steering delay",set:{resolution:"1280x720",sharpen:false,fps:30,preset:"PERFORMANCE",bigCores:true,fastMemory:false,frameGen:true,lowLatency:true}}
];
const same=(s,set)=>Object.keys(set).every(k=>s[k]===set[k]);
const isTurnip=s=>/turnip/i.test(s.driver);
function profileName(s,saved){
 for(const p of saved||[])if(same(s,p.set))return p.name;
 for(const p of PROFILES)if(same(s,p.set))return p.name;
 return "Custom";
}
const lines=s=>+s.resolution.split("x")[1];
/* Each step: id, when it applies, what it changes, how to say it. First match wins. */
const SLOW=[
 ["cpu",s=>/COMPAT|INTERM/.test(s.preset),{preset:"PERFORMANCE"},"Use the Fast CPU mode"],
 ["720",s=>lines(s)>720,{resolution:"1280x720"},"Lower the resolution to 720p"],
 ["cores",s=>!s.bigCores,{bigCores:true},"Use the fast cores only"],
 ["540",s=>lines(s)===720,{resolution:"960x540",sharpen:true},"Drop to 540p and sharpen the picture"],
 ["mem",s=>!s.fastMemory&&isTurnip(s),{fastMemory:true},"Turn on fast graphics memory"],
 ["threads",s=>!s.threads,{threads:true},"Spread drawing over more cores (threaded rendering)"],
 ["extreme",s=>s.preset==="PERFORMANCE",{preset:"EXTREME"},"Use the Extreme CPU mode"],
 ["480",s=>lines(s)===540,{resolution:"854x480",sharpen:true},"Drop to 480p"],
 ["gen",s=>!s.frameGen,{frameGen:true,fps:30,lowLatency:true},"Cap at 30 and generate the frames in between"]
];
const CRASH=[
 ["x1",s=>s.forceVulkan,{forceVulkan:false},"Turn off direct graphics (Vulkan)"],
 ["x2",s=>s.threads,{threads:false},"Stop spreading drawing over more cores (threaded rendering)"],
 ["x3",s=>s.frameGen,{frameGen:false},"Turn off frame generation"],
 ["x4",s=>s.fastMemory,{fastMemory:false},"Turn off fast graphics memory"],
 ["x5",s=>/EXTREME|PERFORMANCE/.test(s.preset),{preset:"INTERMEDIATE"},"Use the Middle CPU mode"],
 ["x6",s=>s.dxvk==="2.3.1",{dxvk:"1.10.3"},"Use the older graphics translator (DXVK 1.10.3)"],
 ["x7",s=>s.preset==="INTERMEDIATE",{preset:"COMPATIBILITY"},"Use the Safe CPU mode"],
 ["x8",s=>s.driver!=="System",{driver:"System"},"Use AYN's own graphics driver"]
];
const GLITCH=[
 ["g1",s=>s.fastMemory,{fastMemory:false},"Turn off fast graphics memory"],
 ["g2",s=>s.frameGen,{frameGen:false},"Turn off frame generation"],
 ["g3",s=>s.forceVulkan,{forceVulkan:false},"Turn off direct graphics (Vulkan)"],
 ["g4",s=>s.threads,{threads:false},"Stop spreading drawing over more cores (threaded rendering)"],
 ["g5",s=>s.dxvk==="2.3.1",{dxvk:"1.10.3"},"Use the older graphics translator (DXVK 1.10.3)"],
 ["g6",s=>s.driver!=="System",{driver:"System"},"Use AYN's own graphics driver"]
];
/* memory per build: bad = step ids that broke things, last = {id,before} from the latest applied step */
function advise(result,s,memory){
 const m=memory||{},bad=m.bad||[];
 if((result==="crash"||result==="glitch")&&m.last&&m.last.before)
  return{undo:true,id:m.last.id,set:m.last.before,text:"Undo the last change, since it was fine before"};
 const list={slow:SLOW,crash:CRASH,glitch:GLITCH}[result]||[];
 for(const[id,when,set,text]of list)if(!bad.includes(id)&&when(s))return{id,set,text};
 return null;
}
const pick=(s,keys)=>keys.reduce((o,k)=>(o[k]=s[k],o),{});
/* Only accepts known settings with sensible values, because tunes can come from other people. */
function cleanTune(raw){
 const o={},ok={resolution:v=>/^(854x480|960x540|1280x720|1920x1080)$/.test(v),fps:v=>[0,30,40,60].includes(v),
  preset:v=>/^(COMPATIBILITY|INTERMEDIATE|PERFORMANCE|EXTREME)$/.test(v),dxvk:v=>/^(2\.3\.1|1\.10\.3)$/.test(v),
  driver:v=>typeof v==="string"&&/^[\w .()+-]{1,60}$/.test(v)};
 for(const k in DEFAULTS){if(!raw||!(k in raw)||k==="extraArgs")continue;
  if(ok[k]?ok[k](raw[k]):typeof raw[k]==="boolean")o[k]=raw[k];}
 return o;
}
const tuneToText=(name,s)=>"Runners Dual Screen tune: "+btoa(unescape(encodeURIComponent(JSON.stringify({name,set:Object.assign({},s,{extraArgs:undefined})}))));
function textToTune(text){
 try{const m=/tune:\s*([A-Za-z0-9+/=]+)/.exec(text||"");const o=JSON.parse(decodeURIComponent(escape(atob(m[1]))));
  const set=cleanTune(o.set);return Object.keys(set).length<5?null:{name:String(o.name||"Shared tune").slice(0,30),set};}catch(e){return null;}
}
/* ---- Auto Tune: one change per test, judged by a measured minute of driving ---- */
const RUNGS=["854x480","960x540","1280x720","1920x1080"];
const AUTO_ORDER={
 cpu:["cpu","cores","extreme","threads","720","540","mem","480"],     // the processor holds it back: the picture can stay
 gpu:["720","540","mem","cpu","cores","480","threads","extreme"],     // the graphics chip is flat out: draw fewer pixels
 any:["cpu","720","cores","540","mem","threads","extreme","480"]
};
function autoNew(kind,tune,target,bad){return{kind,target,orig:Object.assign({},tune),best:null,bad:(bad||[]).slice(),tried:[],runs:[],done:false,trying:{id:"base",set:{},text:"Your tune as it is"}};}
/* Tests run without a cap or made-up frames, so the numbers show what the Thor can really do. */
const autoTune=a=>Object.assign({},a.best?a.best.set:a.orig,a.trying.set,{fps:0,frameGen:false,hud:true});
const holds=(r,target)=>r.low>=target&&r.fps>=target*1.08;
function autoNext(a){
 const s=Object.assign({},a.best.set,{frameGen:false}),used=id=>a.bad.includes(id)||a.tried.includes(id);
 a.trying=null;
 if(a.runs.length<9){
  if(holds(a.best,a.target)){
   // Plenty to spare, so spend it on a sharper picture. Never climb back to a size that was already too slow.
   const up=RUNGS[RUNGS.indexOf(s.resolution)+1];
   if(up&&a.best.low>=a.target*1.5&&!used("up"+up)&&!a.lowered)a.trying={id:"up"+up,up:true,set:{resolution:up,sharpen:false},text:"Raise the resolution to "+up.split("x")[1]+"p"};
  }else for(const id of AUTO_ORDER[a.best.gpu>=85?"gpu":a.best.gpu>=0?"cpu":"any"]){
   const step=SLOW.find(x=>x[0]===id);
   if(!used(id)&&step[1](s)){a.trying={id,set:step[2],text:step[3]};break;}
  }
 }
 a.done=!a.trying;
}
/* r is {fps,low,gpu}. Returns whether the change was kept. */
function autoTake(a,r){
 const t=a.trying,b=a.best;
 const kept=!b||(t.up?holds(r,a.target):r.fps>=b.fps*1.04&&r.low>=b.low*.95||r.low>=b.low*1.08&&r.fps>=b.fps*.98);
 a.runs.push({text:t.text,fps:r.fps,low:r.low,kept});
 a.tried.push(t.id);
 if(kept){a.best={fps:r.fps,low:r.low,gpu:r.gpu,set:Object.assign({},b?b.set:a.orig,t.set)};if(b&&t.set.resolution&&!t.up)a.lowered=true;}
 autoNext(a);
 return kept;
}
function autoCrash(a){
 a.runs.push({text:a.trying.text,crashed:true,kept:false});
 a.tried.push(a.trying.id);
 if(!a.best){a.done=true;a.trying=null;return;} // it can't run as it is, so there's nothing to compare with
 a.bad.push(a.trying.id);
 autoNext(a);
}
/* The tune to keep: the best one, capped at a speed it can hold. */
function autoResult(a){
 if(!a.best)return Object.assign({},a.orig);
 const cap=holds(a.best,a.target)?a.target:[60,40,30].find(c=>c<=a.target&&a.best.low>=c)||30;
 return Object.assign({},a.best.set,{fps:cap,frameGen:false,hud:a.orig.hud});
}
if(typeof module!=="undefined")module.exports={autoNew,autoTune,autoNext,autoTake,autoCrash,autoResult,holds,DEFAULTS,PROFILES,profileName,advise,cleanTune,tuneToText,textToTune,SLOW,CRASH,GLITCH,pick};
