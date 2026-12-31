/* Auto Tune against a pretend game, whose speed is set by whichever of the processor or graphics chip is slower. */
const L=require('../app/src/main/assets/runners/logic.js');let n=0;const ok=(c,m)=>{if(!c)throw Error('FAIL '+m);n++;console.log('ok  '+m)};
const PX={"854x480":.41,"960x540":.52,"1280x720":.92,"1920x1080":2.07};
const world=(cpu,gpu,crash=[])=>s=>{
 if(crash.some(f=>f(s)))return null;
 const c=cpu*({COMPATIBILITY:.6,INTERMEDIATE:.8,PERFORMANCE:1,EXTREME:1.08}[s.preset])*(s.bigCores?1:.85)*(s.threads?1.1:1),g=gpu/PX[s.resolution]*(s.fastMemory?1.06:1),fps=Math.min(c,g);
 return{fps,low:Math.floor(fps*.88),gpu:Math.round(100*fps/g)};};
const drive=(w,target,over)=>{const a=L.autoNew('alpha',Object.assign({},L.DEFAULTS,{resolution:'960x540'},over),target);let guard=0;while(!a.done){if(++guard>12)throw Error('never ends');const t=L.autoTune(a);if(t.fps!==0||t.frameGen||!t.hud)throw Error('test must run uncapped');const r=w(t);r?L.autoTake(a,r):L.autoCrash(a)}return a};
let a=drive(world(80,200),30);ok(L.autoResult(a).resolution==='1920x1080'&&L.autoResult(a).fps===30,'plenty of power raises the picture and caps at the target');
a=drive(world(50,100),40);ok(a.runs.length===2&&L.autoResult(a).preset==='PERFORMANCE'&&L.autoResult(a).resolution==='960x540','processor limited: faster CPU mode, picture untouched');
a=drive(world(90,25),30,{resolution:'1280x720',sharpen:false});ok(L.autoResult(a).resolution==='960x540'&&L.autoResult(a).sharpen&&a.runs[1].text.includes('540p'),'graphics limited: lowers the resolution first');
ok(!a.runs.some(r=>/Raise/.test(r.text)),'and never climbs back up');
a=drive(world(38,100,[s=>s.preset==='PERFORMANCE']),40);ok(a.bad.includes('cpu')&&L.autoResult(a).preset!=='PERFORMANCE','a change that crashes is dropped and remembered');
a=drive(world(22,18),60);ok(a.done&&a.runs.length<=9&&L.autoResult(a).fps===30,'out of reach: ends with the best it found, capped at 30');
a=drive(()=>null,30);ok(a.done&&!a.best&&JSON.stringify(L.autoResult(a))===JSON.stringify(L.DEFAULTS),'if the first test crashes, nothing changes');
a=drive(world(70,60),30,{frameGen:true,hud:false});ok(L.autoResult(a).hud===false&&!L.autoResult(a).frameGen,'the FPS counter goes back to how it was');
a=drive(world(200,45),40);ok(L.autoResult(a).fps===40&&L.holds(a.best,40),'reaches 40 '+JSON.stringify(a.best));
for(const w of [world(22,18),world(30,200),world(200,20),s=>({fps:20,low:15,gpu:-1})])a=drive(w,60),ok(L.autoResult(a).preset!=='EXTREME'&&!a.tried.includes('extreme'),'never picks Extreme, whose crashes take longer than a test');
ok(L.advise('crash',Object.assign({},L.DEFAULTS,{preset:'EXTREME',threads:true}),{}).set.preset==='PERFORMANCE','after a crash, Extreme goes first');
const flat=L.autoNew('alpha',L.DEFAULTS,60);L.autoTake(flat,{fps:40,low:35,gpu:50});const before=JSON.stringify(flat.best);L.autoTake(flat,{fps:40.5,low:35,gpu:50});ok(JSON.stringify(flat.best)===before&&!flat.runs[1].kept,'a change too small to feel is undone');
a=drive(world(40,100),30,{preset:"EXTREME",fastMemory:true});
ok(!a.tried.includes('cpu')&&!a.tried.includes('mem')&&L.autoResult(a).preset==='INTERMEDIATE'&&!L.autoResult(a).fastMemory,'30 FPS avoids aggressive presets and memory shortcuts');
a=drive(world(90,15),60);
ok(!a.tried.includes('cpu')&&!a.tried.includes('mem')&&a.tried.includes('480'),'GPU saturation cuts pixels before experimental CPU settings');
const just=L.autoNew('alpha',L.DEFAULTS,30);
L.autoTake(just,{fps:32.3,low:30,gpu:95});L.autoTake(just,{fps:32.5,low:30,gpu:95});
ok(just.done&&L.holds(just.best,30),'crossing target counts even under four percent');
console.log(n+' Auto Tune checks passed');
