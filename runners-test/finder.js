/* The search for settings that work, against pretend devices where only some settings get a picture. */
const L=require('../app/src/main/assets/runners/logic.js');let n=0;const ok=(c,m)=>{if(!c)throw Error('FAIL '+m);n++;console.log('ok  '+m)};
const ALL=['System','turnip27.0.0'];
/* world(settings) returns true, or the code of what went wrong. Saves and loads between tries, as a restart does. */
const search=(world,drivers=ALL,tune={},stuck,videos)=>{let f=L.findNew('alpha',Object.assign({},L.DEFAULTS,tune),drivers,stuck,videos),run=0;const seen=[];
 while(f.on){if(++run>20)throw Error('never ends');const t=L.findNext(f,'r'+run);f=JSON.parse(JSON.stringify(f));if(!t)break;
  const s=L.findTune(f,t),r=world(s);seen.push(s);
  L.findTake(f,r===true?{run:'r'+run,state:'works',secs:30}:{run:'r'+run,state:'failed',code:r,why:'no',secs:9,log:['err']});f=JSON.parse(JSON.stringify(f));}
 return{f,seen}};
let r=search(()=>'graphics');
ok(!r.f.got&&!r.f.on&&r.f.tries.length===8,'gives up after 8 tries when nothing works');
ok(new Set(r.seen.map(s=>JSON.stringify(s))).size===8,'every try is different');
ok(r.seen.every(s=>s.hud&&Object.keys(L.cleanTune(s)).length>=Object.keys(L.DEFAULTS).length-1),'every try uses values the app knows, with the FPS counter on');
const first=r.seen[0];ok(first.driver==='System'&&first.dxvk==='1.10.3'&&first.preset==='COMPATIBILITY'&&!first.bigCores&&!first.fastMemory&&first.resolution==='1280x720'&&!first.sharpen&&!first.frameGen&&first.extraArgs==='','starts with the safest settings on the other driver');
ok(r.seen[1].driver==='turnip27.0.0'&&r.seen[2].dxvk==='2.3.1'&&r.seen[4].steady&&/-screen-fullscreen 0 -force-gfx-direct/.test(r.seen[4].extraArgs)&&!r.seen[5].sound&&r.seen[6].dxvk==='wined3d'&&r.seen[7].forceVulkan,'then the other driver, the other translator, and the long shots last');
r=search(()=>'gone',ALL,{driver:'System',dxvk:'1.10.3'});ok(r.seen[0].driver==='turnip27.0.0','on AYN\'s driver already: starts with the community one');
r=search(s=>s.driver==='turnip27.0.0'&&s.dxvk==='2.3.1'&&!s.bigCores||'crash',ALL,{hud:false,extraArgs:'-foo',resolution:'1920x1080',sharpen:true});
ok(r.f.got&&r.f.tries.length===4,'stops at the first that works');const k=L.findKeep(r.f);
ok(k.driver==='turnip27.0.0'&&k.dxvk==='2.3.1'&&k.hud===false&&k.extraArgs===''&&!('set'in k),'keeps those settings, with the FPS counter as it was');
ok(r.f.orig.extraArgs==='-foo'&&r.f.orig.resolution==='1920x1080','remembers the old settings');
r=search(()=>'gone',['System','turnip27.0.0','Turnip_v26','Turnip_v25','Turnip_v24']);
ok(r.f.tries.length===8&&r.seen.filter(s=>/v2/.test(s.driver)).length===2&&r.seen.some(s=>!s.sound)&&r.seen.some(s=>s.steady)&&!r.seen.some(s=>s.forceVulkan),'added drivers get a turn, still 8 tries');
r=search(()=>'gone',['System']);ok(r.seen.every(s=>s.driver==='System')&&r.seen.length===6,'only drivers that are on the device');
r=search(()=>'gone',[]);ok(r.seen.length===6&&r.seen[0].driver==='System','no list of drivers: AYN\'s own');
r=search(s=>s.driver==='System'?'graphics':'gone');ok(r.seen.slice(4).filter(s=>s.dxvk!=='wined3d').every(s=>s.driver==='turnip27.0.0'),'later tries use the driver that got further');
let f=L.findNew('alpha',L.DEFAULTS,ALL);let t=L.findNext(f,'5');
ok(L.findTake(f,{run:'4',state:'failed'})==='cut'&&!t.res,'the result of an older launch is not used');
ok(L.findTake(f,{run:'5',state:'running'})==='cut'&&L.findTake(f,{})==='cut'&&f.on,'no answer: asks instead of going on');
ok(L.findTake(f,{run:'5',state:'stopped'})==='stopped'&&!f.on&&!L.findNext(f,'6')&&f.tries.length===1,'stopping ends it for good');
f=L.findNew('alpha',L.DEFAULTS,ALL);L.findNext(f,'5');ok(L.findTake(f,{run:'5',state:'unsure'})==='unsure'&&f.on,'a picture that was closed early: the person decides');
L.findSay(f,true);ok(f.got&&!f.on&&L.findKeep(f).driver==='System','and can keep it');
ok(L.cleanTune({dxvk:'wined3d'}).dxvk==='wined3d'&&!('dxvk'in L.cleanTune({dxvk:'x'})),'shared tunes accept the basic translator');
r=search(()=>'gone',ALL,{},false,2);ok(r.seen.length===8&&r.seen.filter(s=>s.skipVideos).length===1&&r.seen[6].skipVideos&&!r.seen.some(s=>s.forceVulkan),'nothing drawn: leaving out the videos gets one try');
ok(!search(()=>'gone').seen.some(s=>s.skipVideos)&&!search(()=>'gone',ALL,{},true).seen.some(s=>s.skipVideos),'no loose videos: that try is left out');
r=search(()=>'stuck',ALL,{preset:'PERFORMANCE',extraArgs:'-x'},true,2);ok(r.seen.length===8&&r.seen[0].skipVideos&&r.seen[0].preset==='PERFORMANCE'&&r.seen[0].extraArgs==='-x'&&r.seen[1].otherDecoder&&!r.seen[1].skipVideos,'stuck on a picture: videos first, on your own settings');
ok(r.seen.slice(2).every(s=>s.preset==='COMPATIBILITY'&&!s.skipVideos)&&new Set(r.seen.map(s=>JSON.stringify(s))).size===8&&r.seen.some(s=>!s.sound)&&r.seen.some(s=>s.steady),'then the safe ones');
r=search(s=>s.skipVideos||'stuck',ALL,{},true,1);ok(L.findKeep(r.f).skipVideos===true,'what was found to work stays');
console.log(n+' finder checks passed');
