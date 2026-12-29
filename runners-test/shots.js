const {chromium}=require(process.env.PLAYWRIGHT||'playwright');const path=require('path');
const mock=(o)=>{window.__o=Object.assign({alpha:true,prologue:true,winlator:true,storage:true,launched:[]},o);
 let data=o.seed||localStorage.d||"{}";const o2=window.__o;
 const b=on=>({path:on?"/x/a.exe":"",ok:on,ours:true,unity:"2021.3.16f1",backend:"Mono"});
 window.Native={getData:()=>data,setData:d=>{data=localStorage.d=d},setEditing(){},state:()=>JSON.stringify({itch:o2.itch||{user:"",checked:0,alpha:{},prologue:{}},builds:{alpha:b(o2.alpha),prologue:b(o2.prologue)},battery:{level:78,temp:o2.temp||36.4,charging:false},engine:o2.engine||{ready:true,progress:-1,error:""},newsAt:Date.now(),storage:o2.storage,track:o2.track||"",displays:2,phoneClosed:!!o2.phoneClosed,busy:false}),
 saves:k=>JSON.stringify((o2.vault||{})[k]||{}),
 slotAction(k,a,n,label){
   const v=o2.vault[k];v.slots=v.slots||[];
   if(a==='backup')v.slots[n-1]={label,time:Date.now()};
   (o2.slotCalls||(o2.slotCalls=[])).push([k,a,n,label]);
   setTimeout(()=>onNative('saves',''),15);
 },
 saveAction(k,a){
   const vault=o2.vault||(o2.vault={}), v=vault[k]||(vault[k]={});
   (o2.saveCalls||(o2.saveCalls=[])).push([k,a]);
   if(a==='backup'){v.latest='test.zip';v.time=Date.now()}
   if(a==='enable'||a==='disable')v.auto=a==='enable';
   setTimeout(()=>onNative('saves',o2.response||''),15);
 },
 list:(p,m)=>m==='audio'?JSON.stringify({name:'Download',path:'/d',empty:false,items:[{name:'beat.mp3',path:'/d/beat.mp3',dir:false}]}):JSON.stringify({name:"Download",path:"/d",empty:false,items:[{name:"Up one folder",path:"/",dir:true},{name:"NIGHT-RUNNERS PRIVATE ALPHA v2.83.zip",path:"/d/a.zip",dir:false},{name:"Screenshots",path:"/d/s",dir:true}]}),
 inspect:()=>JSON.stringify({kind:"alpha"}),importBuild(p,k){o2.imp=k},cancelImport(){},launch(k,s){o2.launched.push([k,JSON.parse(s)]);return ""},report:()=>"r",copy(t){o2.clip=t},paste:()=>o2.clip||"",remove(k){o2[k]=false},close(){o2.closed=1},askStorage(){},setUpEngine(){o2.setup=1},engineSettings(){},installDriver:()=>'Turnip_v27_R3',music(v){o2.music=v},itchConnect(){o2.itch={user:'jess',checked:Date.now(),alpha:{name:'NIGHT-RUNNERS PRIVATE ALPHA v3.3.12.zip',date:'2026-12-20T10:00:00Z',size:7.4e9,available:true,update:true,same:false,note:''},prologue:{note:'Not on this account.'}};setTimeout(()=>onNative('itch',''),50)},itchCheck(){},itchDisconnect(){o2.itch=null},itchDownload(k){o2.dl=k},news:()=>JSON.stringify(o2.nonews?[]:[{from:'Kickstarter',title:'Night-Runners Private Alpha v3.4.x Update Log + Dev Update',date:'2026-12-28T15:10:00Z',text:'Sample text for the layout test.',url:'https://www.kickstarter.com/projects/night-runners/night-runners/posts/4896463'},{from:'Kickstarter',title:'Night-Runners Private Alpha v3.3.x Update Log + Dev Update',date:'2026-11-30T15:10:00Z',text:'',url:'https://www.kickstarter.com/projects/night-runners/night-runners/posts/4874754'}]),newsFetch(){},newsOpen(u){o2.post=u},companion(v,h){o2.phone=v;if(h)o2.phoneClosed=false},toMain(c){o2.cmd=c},hasMain:()=>true,setTrack(){o2.track='beat.mp3';return ''},open(w){o2.link=w}};};
(async()=>{const br=await chromium.launch();const out=process.argv[2];const errs=[];let n=0;const ok=(c,m)=>{if(!c)throw Error("FAIL "+m);n++;console.log("ok  "+m)};
 const {scoreTest}=require('../app/src/main/assets/runners/logic.js');
 const testSettings={resolution:'1280x720',fps:30};
 ok(!scoreTest('1,1800,60000,-1',1,testSettings).message.includes('% late'),'native batches omit pacing');
 ok(!scoreTest('2,1000,60000,20',1,testSettings).next,'stale sample rejected');
 ok(!scoreTest('1,1000,50000,20',1,testSettings).next,'incomplete sample rejected');
 ok(!scoreTest('1,1800,60000,0',1,testSettings).next,'stable sample holds settings');
 const open=async(w,h,o={},hash="")=>{const c=await br.newContext({viewport:{width:w,height:h},deviceScaleFactor:1.5});const p=await c.newPage();p.on('pageerror',e=>errs.push(e.message));p.on('console',m=>m.type()==='error'&&errs.push(m.text()));await p.addInitScript(mock,o);await p.goto('file://'+path.resolve('app/src/main/assets/runners/index.html')+hash);await p.evaluate(()=>document.fonts.ready);return p};
 let p=await open(768,432);await p.waitForTimeout(100);ok(await p.evaluate(()=>$('.side .body').classList.contains('down')),'first screen shows there is more below');await p.screenshot({path:out+'/top.png'});
 for(const t of ['picture','speed','news','setup']){await p.click(`[data-tab=${t}]`);await p.screenshot({path:out+`/top-${t}.png`});}
 const wide=await p.evaluate(()=>[...document.querySelectorAll('button')].filter(b=>b.scrollWidth>b.clientWidth+4).map(b=>b.innerText));ok(!wide.length,'no clipped buttons '+wide);
 await p.click('[data-tab=profiles]');await p.click('[data-prof="3"]');ok(/Max FPS, 540p/i.test(await p.innerText('.bay.sel')),'profile applies');
 await p.click('[data-act=go]');await p.waitForTimeout(200);await p.screenshot({path:out+'/card.png'});await p.waitForTimeout(1500);let L=await p.evaluate(()=>__o.launched);ok(L[0][0]==='alpha'&&L[0][1].preset==='EXTREME'&&L[0][1].sharpen,'launch sends the tune');
 await p.evaluate(()=>{D.run.at-=60000;save();onNative('resume',null)});await p.screenshot({path:out+'/ask.png'});
 await p.click('#layer [data-run=slow]');await p.screenshot({path:out+'/advice.png'});ok(/threaded/i.test(await p.innerText('.sheet')),'slow suggests the next unused step');
 await p.click('.sheet .main');await p.waitForTimeout(1700);L=await p.evaluate(()=>__o.launched);ok(L.length===2&&L[1][1].threads===true,'apply and launch');
 await p.evaluate(()=>{D.run.at-=60000;save();onNative('resume',null)});await p.click('#layer [data-run=crash]');ok(/Undo/i.test(await p.innerText('.sheet')),'crash after a change offers undo');await p.click('.sheet .main');await p.waitForTimeout(1700);
 ok(await p.evaluate(()=>D.tunes.alpha.threads===false&&D.memory.alpha.bad.includes('threads')),'undo restores and remembers');
 await p.evaluate(()=>{D.run.at-=60000;save();onNative('resume',null)});await p.click('#layer [data-run=slow]');ok(!/threaded/i.test(await p.innerText('.sheet')),'bad step not offered again');await p.click('[data-s="2"]');
 await p.click('[data-act=share]');await p.click('[data-build=prologue]');await p.waitForTimeout(2600);await p.screenshot({path:out+'/pro.png'});await p.click('[data-act=paste]');await p.click('.sheet .main');ok(await p.evaluate(()=>D.tunes.prologue.preset==='EXTREME'),'share and paste a tune');
 // controller: every control reachable
 for(const t of ['profiles','picture','speed','news','setup']){await p.evaluate(t=>{tab=t;render();document.activeElement.blur()},t);
  const miss=await p.evaluate(()=>{const seen=new Set,q=[$('.go')];while(q.length){const e=q.pop();if(seen.has(e))continue;seen.add(e);for(const d of['up','down','left','right']){e.focus();nav(d);const x=document.activeElement;if(!seen.has(x))q.push(x)}}return focusables().filter(e=>!seen.has(e)).map(e=>e.innerText)});ok(!miss.length,'controller reaches everything on '+t+' '+miss);}
 await p.evaluate(()=>{onNative('pad','r1');onNative('pad','down')});await p.screenshot({path:out+'/focus.png'});
 p=await open(496,432);await p.screenshot({path:out+'/bottom.png'});
 p=await open(496,432,{temp:44},'#dash');await p.evaluate(()=>onNative('news',''));await p.screenshot({path:out+'/phone.png'});
 await p.click('[data-act=phoneGo]');ok(await p.evaluate(()=>__o.cmd)==='go','phone can launch');await p.click('.phone [data-prof="2"]');ok(await p.evaluate(()=>JSON.parse(Native.getData()).tunes.alpha.fps)===0,'phone switches profile');
 await p.evaluate(()=>{const d=JSON.parse(Native.getData());d.run={kind:'alpha',at:Date.now()-47*60000,asked:false,on:true,level:96,hot:40};Native.setData(JSON.stringify(d));onNative('sync',null)});ok(/47 min/.test(await p.innerText('.lcd'))&&/left/.test(await p.innerText('.lcd')),'phone switches to the run with battery estimate');await p.screenshot({path:out+'/dash.png'});
 await p.click('[data-run=good]');await p.evaluate(()=>{endRun();page='log';renderDash()});await p.waitForTimeout(2500);ok(/47 min/.test(await p.innerText('.lcd'))&&/Ran well/.test(await p.innerText('.lcd')),'run lands in the log');await p.screenshot({path:out+'/log.png'});
 await p.click('[data-page=memo]');await p.click('[data-act=memo]');await p.fill('textarea','Buy coilovers\nRace Akira');await p.click('.sheet .main');ok(/coilovers/.test(await p.innerText('.memo')),'memo saves');ok(await p.evaluate(()=>app.scrollWidth<=app.clientWidth),'dashboard fits');
 p=await open(768,432,{alpha:false,prologue:false});await p.click('[data-act=go]');await p.screenshot({path:out+'/import.png'});await p.click('[data-s="1"]');await p.screenshot({path:out+'/files.png'});await p.click('text=NIGHT-RUNNERS PRIVATE');await p.evaluate(()=>onNative('progress',{done:3.1e9,total:7.4e9}));await p.screenshot({path:out+'/progress.png'});ok(await p.evaluate(()=>__o.imp)==='alpha','import starts');
 await p.evaluate(()=>{__o.alpha=true;onNative('imported','alpha')});ok(!(await p.isVisible('.sheet')),'import finishes');
 await p.click('[data-tab=news]');for(const k of['discord','patreon','steam','itch','kickstarter']){await p.click('[data-link='+k+']');ok(await p.evaluate(()=>__o.link)===k,'support link '+k)}
 await p.click('[data-tab=setup]');await p.click('[data-part=screens]');await p.click('[data-act=track]');await p.click('text=beat.mp3');ok(await p.evaluate(()=>__o.music&&N.track==='beat.mp3'),'chosen track plays');await p.locator('[data-sw=music]').scrollIntoViewIfNeeded();await p.waitForTimeout(2500);await p.screenshot({path:out+'/music.png'});await p.click('[data-sw=music]');ok(await p.evaluate(()=>__o.music)===false,'menu music turns off');
 await p.click('[data-tab=news]');await p.waitForTimeout(100);await p.screenshot({path:out+'/news.png'});await p.click('[data-post="0"]');ok(/4896463/.test(await p.evaluate(()=>__o.post)),'news post opens');
 p=await open(496,432,{},'#dash');await p.click('[data-page=run]');await p.screenshot({path:out+'/parked.png'});await p.click('[data-act=demo]');await p.evaluate(()=>{demo=Date.now()-8200});await p.waitForTimeout(200);await p.screenshot({path:out+'/cluster.png'});ok(/Demo/i.test(await p.innerText('#foot')),'demo is labelled');await p.click('[data-act=phone]');ok(await p.isVisible('.keys'),'demo closes');
 p=await open(496,432,{},'#dash');await p.click('[data-page=run]');await p.evaluate(()=>onNative('car',{speed:142.4,rpm:6100,maxRpm:8000,gear:4}));ok(await p.textContent('#spd')==='142'&&await p.textContent('#gear')==='4','live car data shows');await p.evaluate(()=>{liveAt-=5000;refresh()});ok(await p.isVisible('.phone'),'falls back when data stops');
 p=await open(768,432);await p.click('[data-tab=setup]');await p.click('[data-act=connect]');await p.screenshot({path:out+'/connect.png'});await p.click('[data-s=open]');ok(await p.evaluate(()=>__o.link)==='keys','opens the itch.io key page');await p.click('[data-s=paste]');await p.waitForTimeout(150);ok(/Update ready/i.test(await p.innerText('.bay')),'update shows on the sign');await p.waitForTimeout(2500);
 await p.locator('[data-act=download]').scrollIntoViewIfNeeded();await p.screenshot({path:out+'/update.png'});await p.click('[data-act=download]');await p.click('.sheet .main');ok(await p.evaluate(()=>__o.dl)==='alpha','update starts');await p.evaluate(()=>onNative('progress',{done:1e9,total:7.4e9,what:'Downloading'}));ok(/Downloading Private Alpha/i.test(await p.innerText('.sheet')),'download progress');
 p=await open(768,432,{alpha:false,prologue:false,storage:true,engine:{ready:false,progress:-1,error:''}});ok(await p.evaluate(()=>__o.setup)===1,'first run sets up by itself');await p.evaluate(()=>{__o.engine={ready:false,progress:42,error:''};onNative('engine',null)});await p.screenshot({path:out+'/setup.png'});await p.evaluate(()=>{__o.engine={ready:true,progress:-1,error:''};onNative('engine',null)});ok(!(await p.isVisible('.sheet')),'setup closes when ready');
 p=await open(768,432,{engine:{ready:false,progress:-1,error:''}});await p.evaluate(()=>{__o.engine={ready:false,progress:-1,error:'No space.'};onNative('engine',null)});ok(/Try again/i.test(await p.innerText('.sheet')),'failed setup offers a retry');
 p=await open(768,432);await p.click('[data-tab=picture]');await p.click('[data-act=addDriver]');await p.click('text=NIGHT-RUNNERS PRIVATE');ok(await p.evaluate(()=>D.tunes.alpha.driver)==='Turnip_v27_R3','driver zip installs and is picked');
 p=await open(768,432,{seed:JSON.stringify({current:'prologue',run:{kind:'prologue',at:Date.now()-25*60000,asked:false,on:true,level:90,hot:41,seen:Date.now()-30000}})});ok(/how did it run/i.test(await p.innerText('.sheet'))&&await p.evaluate(()=>D.log[0].mins)===25,'a run is logged after the engine restarts the app');
 // design review fixes
 p=await open(768,432);await p.click('[data-tab=setup]');await p.click('[data-part=screens]');await p.evaluate(()=>{__o.phoneClosed=true;onNative('phoneClosed',null)});ok(await p.getAttribute('[data-sw=dash]','aria-checked')==='false','closing the phone turns its switch off');await p.click('[data-sw=dash]');ok(await p.evaluate(()=>__o.phone===true&&D.dash)&&await p.getAttribute('[data-sw=dash]','aria-checked')==='true','the switch brings the phone back');
 for(const t of['game','saves','screens','help']){await p.click('[data-part='+t+']');const miss=await p.evaluate(()=>{const seen=new Set,q=[$('.go')];while(q.length){const e=q.pop();if(seen.has(e))continue;seen.add(e);for(const d of['up','down','left','right']){e.focus();nav(d);const x=document.activeElement;if(!seen.has(x))q.push(x)}}return focusables().filter(e=>!seen.has(e)).map(e=>e.innerText)});ok(!miss.length,'controller reaches everything in Setup, '+t+' '+miss);await p.evaluate(()=>{document.body.classList.remove('pad');document.activeElement.blur()});await p.waitForTimeout(t==='game'?2300:0);await p.screenshot({path:out+'/setup-'+t+'.png'});}
 p=await open(768,432);await p.click('[data-tab=picture]');await p.click('[data-val="960x540"]');await p.click('[data-tab=profiles]');await p.click('[data-prof="0"]');ok(await p.evaluate(()=>tune().fps===30&&tune().sharpen),'profile replaces a custom tune');await p.screenshot({path:out+'/custom.png'});await p.click('[data-prof=c]');ok(await p.evaluate(()=>tune().resolution==='960x540'&&!tune().sharpen&&profileName(tune(),D.saved)==='Custom'),'custom tune comes back');
 await p.click('[data-tab=speed]');ok(!(await p.isVisible('[data-sw=threads]')),'experimental options start folded');await p.click('.fold');ok(await p.isVisible('[data-sw=threads]'),'experimental options open');await p.waitForTimeout(100);await p.screenshot({path:out+'/experimental.png'});
 p=await open(768,432,{alpha:false,prologue:false,storage:false});await p.screenshot({path:out+'/start1.png'});ok(/Allow file access/i.test(await p.innerText('.go'))&&await p.locator('.car.dark').count()===1,'first launch starts with file access and a dark car');await p.evaluate(()=>{__o.storage=true;onNative('resume',null)});await p.screenshot({path:out+'/start2.png'});ok(/Bring in/i.test(await p.innerText('.steps .now')),'then asks for the game');await p.evaluate(()=>{__o.alpha=true;onNative('imported','alpha')});ok(await p.locator('.car.dark').count()===0&&await p.isVisible('[data-prof="1"]'),'importing lights the car and shows the tunes');
 p=await open(496,432,{},'#dash');await p.screenshot({path:out+'/ph-home.png'});ok(await p.evaluate(()=>$('.lcd').scrollHeight<=$('.lcd').clientHeight),'phone home fits without scrolling '+await p.evaluate(()=>$('.lcd').scrollHeight+'/'+$('.lcd').clientHeight));ok(await p.evaluate(()=>getComputedStyle(document.body,':before').animationName)==='none','phone grain holds still');for(const g of['log','memo']){await p.click('[data-page='+g+']');await p.screenshot({path:out+'/ph-'+g+'.png'})}
 await p.click('[data-page=run]');await p.click('[data-act=closeDash]');ok(await p.evaluate(()=>__o.closed)===1,'phone can be put away');
 p=await open(496,432,{seed:JSON.stringify({run:{kind:'alpha',at:Date.now()-20*60000,asked:false,on:true,level:90,hot:40}})},'#dash');ok(await p.evaluate(()=>{page='home';renderDash();return !$('[data-act=phoneGo]')}),'no launch button on the phone during a run');await p.evaluate(()=>{page='run';renderDash()});await p.click('[data-run=slow]');await p.evaluate(()=>refresh());await p.click('.sheet .main');ok(await p.evaluate(()=>JSON.parse(Native.getData()).tunes.alpha.preset)==='PERFORMANCE','a change picked on the phone is saved even after a refresh');
 p=await open(768,432);
 await p.click('[data-tab=speed]');
 await p.click('[data-act=testRun]');
 await p.waitForFunction(()=>__o.launched.length===1);
 await p.evaluate(()=>{
   Native.sample=()=>__o.launched[0][1].sampleId+',1200,60000,90';
   onNative('resume',null);
 });
 ok(/20.0 updates/.test(await p.innerText('body')),'measured sample appears on return');
 await p.evaluate(()=>{N.builds.alpha.stamp='another-build';render()});
 ok(!await p.locator('[data-act=applyTest]').count(),'different builds hide old test suggestions');
 await p.evaluate(()=>{delete N.builds.alpha.stamp;render()});
 await p.click('[data-act=applyTest]');
 ok(await p.evaluate(()=>JSON.parse(Native.getData()).tunes.alpha.resolution==='960x540'),'test changes one resolution step');
 await p.click('[data-act=undoTest]');
 ok(await p.evaluate(()=>JSON.parse(Native.getData()).tunes.alpha.resolution==='1280x720'),'restore previous resolution');
 p=await open(768,432,{seed:JSON.stringify({current:'prologue'}),response:'Backup saved'});
 await p.click('[data-tab=setup]');await p.click('[data-part=saves]');
 ok(/Prologue saves/i.test(await p.innerText('#panel'))&&!await p.locator('[data-save=restore]').count(),'empty backups show the selected game without restore latest');
 await p.click('[data-save=backup]');await p.waitForSelector('.sheet [data-s="0"]');
 ok((await p.innerText('.sheet')).includes('Backup saved')&&await p.isVisible('[data-save=export]'),'backup success exposes export');
 await p.click('.sheet [data-s="0"]');await p.evaluate(()=>{__o.response=""});
 await p.click('[data-sw=autoBackup]');await p.waitForSelector('[data-sw=autoBackup][aria-checked=true]');
 await p.click('[data-save=export]');await p.waitForSelector('.sheet',{state:'hidden'});
 ok(await p.evaluate(()=>JSON.stringify(__o.saveCalls)===JSON.stringify([['prologue','backup'],['prologue','enable'],['prologue','export']])),'local backup, auto setting and export target Prologue');
 await p.click('[data-slot=prev]');
 ok(/Slot 10/.test(await p.innerText('#panel')),'slot wrap');
 await p.click('[data-slot=backup]');await p.fill('.sheet input','First car');await p.click('.sheet [data-s="0"]');
 await p.waitForSelector('[data-slot=restore]');
 ok(/First car/.test(await p.innerText('#panel')),'named slot appears');
 for(const act of ['backup','restore']){
   await p.click('[data-slot='+act+']');
   ok(await p.evaluate(()=>document.activeElement.innerText.toLowerCase()==='cancel'),'safe slot '+act);
   await p.click('.sheet [data-s="0"]');
 }
 await p.click('[data-slot=export]');await p.waitForSelector('.sheet',{state:'hidden'});
 await p.click('[data-slot=restore]');await p.click('.sheet [data-s="1"]');await p.waitForSelector('.sheet',{state:'hidden'});
 ok(await p.evaluate(()=>__o.slotCalls.map(c=>c.slice(0,3).join('/')).join(',')==='prologue/backup/10,prologue/export/10,prologue/restore/10'),'slot actions respect edition and cancellation');
 await p.screenshot({path:out+'/saves.png'});
 for(const action of ['restore','import']){
   await p.click('[data-save='+action+']');
   ok(/overwrites your current Prologue/i.test(await p.innerText('.sheet'))&&await p.evaluate(()=>document.activeElement.innerText.toLowerCase()==='cancel'),'safe default for '+action);
   await p.click('.sheet [data-s="0"]');
 }
 ok(await p.evaluate(()=>__o.saveCalls.length===3),'cancel never touches game saves');
 await p.click('[data-save=restore]');await p.click('.sheet [data-s="1"]');await p.waitForSelector('.sheet',{state:'hidden'});
 await p.evaluate(()=>{__o.response='Archive belongs to another edition'});
 await p.click('[data-save=import]');await p.click('.sheet [data-s="1"]');await p.waitForSelector('.sheet [data-s="0"]');
 ok(/another edition/.test(await p.innerText('.sheet'))&&await p.evaluate(()=>__o.saveCalls.slice(3).map(c=>c[1]).join(',')==='restore,import'),'confirmed restore and picker failures are reported');
 await p.click('.sheet [data-s="0"]');await p.evaluate(()=>{N.playing=true;render()});
 ok(!await p.locator('[data-save]').count(),'no save actions during gameplay');
 ok(!errs.length,'no script errors '+errs);console.log(n+' passed');await br.close()})().catch(e=>{console.error(e);process.exit(1)});
