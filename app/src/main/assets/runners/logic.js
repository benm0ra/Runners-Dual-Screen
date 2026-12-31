/* Tuning rules. No screen code, so it can be tested on its own. */
const DEFAULTS={driver:"turnip27.0.0",resolution:"960x540",fps:30,preset:"INTERMEDIATE",dxvk:"2.3.1",bigCores:true,fastMemory:false,forceVulkan:false,hud:true,sharpen:true,frameGen:false,lowLatency:false,threads:false,extraArgs:"",steady:false,sound:true,otherDecoder:false,skipVideos:false};
/* Measured on a real Thor Max: driving through town at 540p and 30 FPS keeps the graphics chip 85% busy at its top speed, so 720p can't hold 30
   unless the game's own graphics are lowered. Both keep the processor's memory order on. The graphics chip was the limit, and the bolder CPU modes crashed. */
const PROFILES=[
 {name:"Steady 30",about:"540p · Sharpened · 30 FPS cap",set:{resolution:"960x540",sharpen:true,fps:30,preset:"INTERMEDIATE",bigCores:true,fastMemory:false,frameGen:false,lowLatency:false,threads:false,steady:false}},
 {name:"High FPS",about:"480p · Sharpened · Uncapped",set:{resolution:"854x480",sharpen:true,fps:0,preset:"INTERMEDIATE",bigCores:true,fastMemory:false,frameGen:false,lowLatency:true,threads:false,steady:false}}
];
/* The five profiles up to 1.11: [resolution, fps, sharpen, frameGen, bigCores, lowLatency, the mode that takes over]. Anything else is your own, and Safe may be the only one that runs. */
const OLD=[["960x540",30,true,false,false,false,0],["1280x720",30,false,false,true,false,0],["1280x720",30,false,true,true,true,0],["1280x720",0,false,false,true,true,1],["960x540",0,true,false,true,true,1]];
function fromOld(s){
 const o=s.preset!=="COMPATIBILITY"&&OLD.find(o=>["resolution","fps","sharpen","frameGen","bigCores","lowLatency"].every((k,i)=>s[k]===o[i]));
 return o?Object.assign({},s,PROFILES[o[6]].set):s;
}
const same=(s,set)=>Object.keys(set).every(k=>s[k]===set[k]);
const isTurnip=s=>/turnip/i.test(s.driver);
function profileName(s,saved){
 for(const p of saved||[])if(same(s,p.set))return p.name;
 for(const p of PROFILES)if(same(s,p.set))return p.name;
 return "Custom";
}
const lines=s=>+s.resolution.split("x")[1];
/* Each step: id, when it applies, what it changes, how to say it. First match wins. Pixels first, because on a real Thor the graphics chip was the limit. */
const SLOW=[
 ["720",s=>lines(s)>720,{resolution:"1280x720"},"Lower the resolution to 720p"],
 ["cores",s=>!s.bigCores,{bigCores:true},"Use the fast cores only"],
 ["540",s=>lines(s)===720,{resolution:"960x540",sharpen:true},"Drop to 540p and sharpen the picture"],
 ["480",s=>lines(s)===540,{resolution:"854x480",sharpen:true},"Drop to 480p"],
 ["cpu",s=>/COMPAT|INTERM/.test(s.preset),{preset:"PERFORMANCE"},"Try Fast CPU mode (may crash)"],
 ["mem",s=>!s.fastMemory&&isTurnip(s),{fastMemory:true},"Turn on fast graphics memory"],
 ["threads",s=>!s.threads,{threads:true},"Spread drawing over more cores (threaded rendering)"],
 ["extreme",s=>s.preset==="PERFORMANCE",{preset:"EXTREME"},"Use the Extreme CPU mode. It can crash after a while"],
 ["gen",s=>!s.frameGen,{frameGen:true,fps:30,lowLatency:true},"Cap at 30 and generate the frames in between"]
];
const CRASH=[
 ["x0",s=>s.preset==="EXTREME",{preset:"PERFORMANCE"},"Turn off the Extreme CPU mode"], // the first crash on a real Thor, 11 minutes in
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
 for(const[id,when,set,text]of list){
  if(result==="slow" && s.fps===30 && ["cpu","mem","extreme","gen"].includes(id))continue;
  if(!bad.includes(id)&&when(s))return{id,set,text};
 }
 return null;
}
const pick=(s,keys)=>keys.reduce((o,k)=>(o[k]=s[k],o),{});
/* Only accepts known settings with sensible values, because tunes can come from other people. */
function cleanTune(raw){
 const o={},ok={resolution:v=>/^(854x480|960x540|1280x720|1920x1080)$/.test(v),fps:v=>[0,30,40,60].includes(v),
  preset:v=>/^(COMPATIBILITY|INTERMEDIATE|PERFORMANCE|EXTREME)$/.test(v),dxvk:v=>/^(2\.3\.1|1\.10\.3|wined3d)$/.test(v),
  driver:v=>typeof v==="string"&&/^[\w .()+-]{1,60}$/.test(v)};
 for(const k in DEFAULTS){if(!raw||!(k in raw)||k==="extraArgs")continue;
  if(ok[k]?ok[k](raw[k]):typeof raw[k]==="boolean")o[k]=raw[k];}
 return o;
}
/* Only what is understood comes back from the copy outside the app, because other apps can write to that folder. */
function cleanBackup(raw,drivers){
 const r=raw&&typeof raw==="object"?raw:{},obj=v=>v&&typeof v==="object"?v:{},text=(v,n)=>typeof v==="string"?v.slice(0,n):"",num=v=>typeof v==="number"&&isFinite(v)?v:0;
 const kinds=["alpha","prologue"],ids=[SLOW,CRASH,GLITCH].flat().map(x=>x[0]);
 const set=v=>{const t=cleanTune(v);if(t.driver&&drivers&&!drivers.includes(t.driver))delete t.driver;return t;}; // added drivers went with the app
 const o={tunes:{},good:{},custom:{},memory:{},memo:{}};
 for(const k of kinds){
  o.tunes[k]=Object.assign({},DEFAULTS,set(obj(r.tunes)[k]));
  if(obj(r.good)[k])o.good[k]=Object.assign({},DEFAULTS,set(r.good[k]));
  if(obj(r.custom)[k])o.custom[k]=set(r.custom[k]);
  const bad=obj(obj(r.memory)[k]).bad;o.memory[k]=Array.isArray(bad)?{bad:bad.filter(x=>ids.includes(x))}:{};
  if(text(obj(r.memo)[k],1))o.memo[k]=text(r.memo[k],5000);
 }
 o.saved=(Array.isArray(r.saved)?r.saved:[]).slice(0,40).map(p=>({name:text(obj(p).name,30),set:set(obj(p).set)})).filter(p=>p.name&&Object.keys(p.set).length>4);
 o.log=(Array.isArray(r.log)?r.log:[]).slice(0,30).map(obj).filter(l=>kinds.includes(l.k)&&num(l.at)).map(l=>({k:l.k,at:l.at,mins:num(l.mins),tune:text(l.tune,80),res:/^(good|slow|glitch|crash)$/.test(l.res)?l.res:"",used:num(l.used),hot:num(l.hot)}));
 o.current=kinds.includes(r.current)?r.current:"alpha";o.dash=r.dash!==false;o.swap=r.swap===true;o.audio=[0,1,2].includes(r.audio)?r.audio:r.music===false?1:0;
 return o;
}
/* Adds it to what is here. Anything the person already did in this install wins. */
function addBackup(d,b){
 for(const k of ["alpha","prologue"]){
  if(same(d.tunes[k],DEFAULTS)){d.tunes[k]=b.tunes[k];d.memory[k]=b.memory[k];if(b.good[k]&&!d.good[k])d.good[k]=b.good[k];if(b.custom[k]&&!d.custom[k])d.custom[k]=b.custom[k];}
  if(b.memo[k]&&!d.memo[k])d.memo[k]=b.memo[k];
 }
 d.saved=d.saved.concat(b.saved.filter(p=>!d.saved.some(x=>x.name===p.name)));
 const fresh=!d.log.length;
 d.log=d.log.concat(b.log.filter(l=>!d.log.some(x=>x.at===l.at))).sort((x,y)=>y.at-x.at).slice(0,30);
 if(fresh){d.current=b.current;d.dash=b.dash;d.swap=b.swap;d.audio=b.audio;}
 return d;
}
const tuneToText=(name,s)=>"Runners Dual Screen tune: "+btoa(unescape(encodeURIComponent(JSON.stringify({name,set:Object.assign({},s,{extraArgs:undefined})}))));
function textToTune(text){
 try{const m=/tune:\s*([A-Za-z0-9+/=]+)/.exec(text||"");const o=JSON.parse(decodeURIComponent(escape(atob(m[1]))));
  const set=cleanTune(o.set);return Object.keys(set).length<5?null:{name:String(o.name||"Shared tune").slice(0,30),set};}catch(e){return null;}
}
/* ---- Auto Tune: one change per test, judged by a measured minute of driving ---- */
const RUNGS=["854x480","960x540","1280x720","1920x1080"];
/* Extreme isn't here: its crashes take minutes to show, so a one-minute test would wrongly pick it. */
const AUTO_ORDER={
 cpu:["cpu","cores","threads","720","540","mem","480"],     // the processor holds it back: the picture can stay
 gpu:["720","540","480","cores","threads"],     // the graphics chip is flat out: draw fewer pixels
 any:["720","cores","540","480","threads"]
};
function autoNew(kind,tune,target,bad){
 const base=Object.assign({},tune);
 // A minute cannot establish long-term stability of the aggressive CPU modes.
 if(base.preset==="EXTREME" || (target===30 && base.preset==="PERFORMANCE"))base.preset="INTERMEDIATE";
 if(target===30)base.fastMemory=false;
 return{kind,target,base,orig:Object.assign({},tune),best:null,bad:(bad||[]).slice(),tried:[],runs:[],done:false,trying:{id:"base",set:{},text:"Your tune as it is"}};}
/* Tests run without a cap or made-up frames, so the numbers show what the Thor can really do. */
const autoTune=a=>Object.assign({},a.best?a.best.set:a.base||a.orig,a.trying.set,{fps:0,frameGen:false,hud:true});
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
   if(a.target===30 && (id==="cpu"||id==="mem"))continue;
   if(!used(id)&&step[1](s)){a.trying={id,set:step[2],text:step[3]};break;}
  }
 }
 a.done=!a.trying;
}
/* r is {fps,low,gpu}. Returns whether the change was kept. */
function autoTake(a,r){
 const t=a.trying,b=a.best;
 const kept=!b||holds(r,a.target)&&!holds(b,a.target)||(t.up?holds(r,a.target):r.fps>=b.fps*1.04&&r.low>=b.low*.95||r.low>=b.low*1.08&&r.fps>=b.fps*.98);
 a.runs.push({text:t.text,fps:r.fps,low:r.low,kept});
 a.tried.push(t.id);
 if(kept){a.best={fps:r.fps,low:r.low,gpu:r.gpu,set:Object.assign({},b?b.set:a.base||a.orig,t.set)};if(b&&t.set.resolution&&!t.up)a.lowered=true;}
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
/* ---- Finding settings that work: launches the game with one set after another until it runs ---- */
const FIND_MAX=8,BUNDLED="turnip27.0.0";
/* What every try starts from: nothing that trades safety for speed. */
const SAFE={resolution:"1280x720",fps:30,preset:"COMPATIBILITY",dxvk:"1.10.3",bigCores:false,fastMemory:false,forceVulkan:false,sharpen:false,frameGen:false,lowLatency:false,threads:false,extraArgs:"",steady:false,sound:true};
/* drivers are the ones that are really on this device. The person's own settings are never touched during the search. */
/* stuck means the game shows something but doesn't get further, so only the person can tell whether a try works. videos is how many loose ones the game has. */
function findNew(kind,tune,drivers,stuck,videos){return{kind,orig:Object.assign({},DEFAULTS,tune),drivers:(drivers||[]).slice(),stuck:!!stuck,videos:videos||0,tries:[],on:true,got:false};}
/* Most likely fix first. The first two are the safest settings on each driver, and the rest change one more thing.
   A game that already shows something keeps the person's own settings for the first tries, which are about its videos. */
function findList(f){
 const has=d=>f.drivers.includes(d),name=d=>d==="System"?"AYN's own graphics driver":d===BUNDLED?"community graphics driver":"added driver "+d;
 const mine=["System",BUNDLED].filter(has),order=f.orig.driver==="System"?mine.reverse():mine; // start with the one that isn't failing now
 const list=[],add=(id,set,text,spare)=>list.push({id,set,text,spare:spare||0});
 const [a,b]=order.length?order:["System"];
 const own=set=>Object.assign({},f.orig,set);
 if(f.stuck){
  if(f.videos)add("videos",own({skipVideos:true}),"without the game's videos");
  add("decoder",own({skipVideos:false,otherDecoder:true}),"another video decoder");
 }
 add("safe:"+a,{driver:a},"safest settings, "+name(a));
 if(b)add("safe:"+b,{driver:b},"safest settings, "+name(b));
 add("new:"+a,{driver:a,dxvk:"2.3.1"},"newer graphics translator, "+name(a),f.stuck?3:0);
 if(b)add("new:"+b,{driver:b,dxvk:"2.3.1"},"newer graphics translator, "+name(b),f.stuck?2:0);
 for(const d of f.drivers.filter(d=>d!=="System"&&d!==BUNDLED).slice(0,2))add("safe:"+d,{driver:d},name(d));
 // From here, use whichever driver got past the graphics stage, if one did.
 const past=f.tries.find(t=>/^(safe|new):/.test(t.id)&&t.res&&t.code!=="graphics"&&t.code!=="engine"),best=past?{driver:past.set.driver,dxvk:past.set.dxvk}:{driver:a};
 add("simple",Object.assign({},best,{extraArgs:"-screen-fullscreen 0 -force-gfx-direct",steady:true}),"a window and simpler drawing");
 add("sound",Object.assign({},best,{sound:false}),"without sound");
 if(f.videos&&!f.stuck)add("videos",Object.assign({},best,{skipVideos:true}),"without the game's videos");
 add("basic",{driver:a,dxvk:"wined3d"},"basic graphics translator, which needs no Vulkan",1);
 add("vulkan",{driver:has(BUNDLED)?BUNDLED:a,forceVulkan:true},"direct graphics, without a translator",4); // most Unity builds, this one too, only bring D3D11
 while(list.length>FIND_MAX){const s=Math.max(...list.map(x=>x.spare));list.splice(list.findIndex(x=>x.spare===s),1);}
 return list;
}
/* The full settings of a try. The FPS counter is on because the app counts frames to tell a picture from an error message. */
const findTune=(f,t)=>Object.assign({},f.orig,t.set,{hud:true});
/* Adds the next try and returns it, or ends the search. run is the id of its launch. */
function findNext(f,run){
 const t=f.on&&f.tries.length<FIND_MAX?findList(f).find(x=>!f.tries.some(y=>y.id===x.id)):null;
 if(!t){f.on=false;return null;}
 const next={id:t.id,text:t.text,set:Object.assign({},t.set.resolution?{}:SAFE,t.set),run};
 f.tries.push(next);
 return next;
}
const findLast=f=>f.tries[f.tries.length-1];
/* What to do after a launch, from what Android noted about it: "works", "failed", "stopped", "unsure" or "cut" when there is no answer. */
function findTake(f,o){
 const t=findLast(f);
 if(!t)return "cut";
 if(t.res)return t.res;
 if(!o||String(o.run)!==String(t.run)||o.state==="running"&&(o.live||!o.drawn))return "cut";
 t.res=o.state==="running"?"unsure":o.state;t.code=o.code||"";t.why=o.why||"";t.secs=o.secs||0;t.log=(o.log||[]).slice(0,24);
 if(t.res==="works"){f.got=true;f.on=false;}
 if(t.res==="stopped")f.on=false;
 return t.res;
}
/* The person said whether the game showed up. */
function findSay(f,ok,why){const t=findLast(f);t.res=ok?"works":"failed";t.why=ok?"":why||"It didn't run properly.";if(ok){f.got=true;f.on=false;}}
/* The settings to keep. */
const findKeep=f=>Object.assign({},findTune(f,findLast(f)),{hud:f.orig.hud});
const findCount=f=>Math.min(FIND_MAX,findList(f).length);
if(typeof module!=="undefined")module.exports={cleanBackup,addBackup,FIND_MAX,SAFE,findNew,findList,findTune,findNext,findTake,findSay,findKeep,findCount,findLast,autoNew,autoTune,autoNext,autoTake,autoCrash,autoResult,holds,DEFAULTS,PROFILES,fromOld,profileName,advise,cleanTune,tuneToText,textToTune,SLOW,CRASH,GLITCH,pick};
