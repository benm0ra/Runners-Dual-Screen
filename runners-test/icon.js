const {chromium}=require('/opt/npm-tools/node_modules/playwright');const fs=require('fs');
// Android's icon canvas is 108 wide; launchers may crop to the middle 66, so the lamps stay inside it.
const defs=`<defs><radialGradient id="g" cx=".5" cy=".36" r=".72"><stop offset="0" stop-color="#3d5847"/><stop offset=".5" stop-color="#17241d"/><stop offset="1" stop-color="#040605"/></radialGradient>
<linearGradient id="m" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#93a298"/><stop offset=".35" stop-color="#36433b"/><stop offset="1" stop-color="#090d0b"/></linearGradient>
<radialGradient id="b"><stop offset="0" stop-color="#ff3a30" stop-opacity=".95"/><stop offset=".45" stop-color="#ff1a10" stop-opacity=".4"/><stop offset="1" stop-color="#ff1a10" stop-opacity="0"/></radialGradient>
<linearGradient id="l" x1="1" x2="0"><stop offset="0" stop-color="#ff3b30"/><stop offset="1" stop-color="#ff2a22" stop-opacity=".15"/></linearGradient><linearGradient id="r" x1="0" x2="1"><stop offset="0" stop-color="#ff3b30"/><stop offset="1" stop-color="#ff2a22" stop-opacity=".15"/></linearGradient></defs>`;
const bg=`<rect width="108" height="108" fill="url(#g)"/><rect y="74" width="108" height="34" fill="#030403"/><g transform="rotate(-3 54 25)"><rect x="33" y="22.6" width="42" height="5" rx="2.5" fill="#bfffd0" opacity=".28"/><rect x="35" y="24" width="38" height="2.2" rx="1" fill="#f2fff3"/></g>`;
const lamp=x=>`<circle cx="${x}" cy="59" r="6" fill="#ff2a22" stroke="#ffa79f" stroke-width=".9"/><circle cx="${x}" cy="59" r="2.6" fill="#fff3f0"/>`;
const xs=[28.5,41.5,66.5,79.5];
const car=`<ellipse cx="54" cy="83" rx="43" ry="4.5" fill="#8d0d08" opacity=".75"/><path d="M19 70H33V82Q26 84 20 82ZM75 70H89L88 82Q82 84 75 82Z" fill="#010202"/>
<path d="M29 50L38 35.5Q54 31.5 70 35.5L79 50Z" fill="#050807"/><path d="M27 50L36.5 34.5Q54 30 71.5 34.5L81 50H77L69 37.3Q54 33.8 39 37.3L31 50Z" fill="url(#m)"/><path d="M19 42.6H89L87.6 45.6H20.4Z" fill="#a7b5ab"/><path d="M29 45H32V51H29ZM76 45H79V51H76Z" fill="#55635a"/>
<path d="M18 53Q19 49.5 27 49.5H81Q89 49.5 90 53L93.5 66Q94.5 76 90 77H18Q13.5 76 14.5 66Z" fill="url(#m)"/><path d="M19 51.5H89L91 67H17Z" fill="#040605"/>
<rect x="-6" y="57.7" width="35" height="1.7" fill="url(#l)"/><rect x="-6" y="60.6" width="35" height=".9" fill="url(#l)"/><rect x="79" y="57.7" width="35" height="1.7" fill="url(#r)"/><rect x="79" y="60.6" width="35" height=".9" fill="url(#r)"/>
<circle cx="35" cy="59" r="22" fill="url(#b)"/><circle cx="73" cy="59" r="22" fill="url(#b)"/>${xs.map(lamp).join('')}`;
const scan=`<g opacity=".17">${Array.from({length:36},(_,i)=>`<rect y="${i*3}" width="108" height="1" fill="#000"/>`).join('')}</g>`;
const mono=`<path d="M27 50L36.5 34.5Q54 30 71.5 34.5L81 50H77L69 37.3Q54 33.8 39 37.3L31 50Z"/><path d="M19 42.6H89L87.6 45.6H20.4Z"/><path fill-rule="evenodd" d="M18 53Q19 49.5 27 49.5H81Q89 49.5 90 53L93.5 66Q94.5 76 90 77H18Q13.5 76 14.5 66Z${xs.map(x=>`M${x-6} 60a6 6 0 1 0 12 0a6 6 0 1 0 -12 0Z`).join('')}"/>${xs.map(x=>`<circle cx="${x}" cy="60" r="2.6"/>`).join('')}`;
const scaled=s=>`<g transform="translate(54 56) scale(.8) translate(-54 -56)">${s}</g>`;
const svg=(b,vb='0 0 108 108')=>`<svg xmlns="http://www.w3.org/2000/svg" viewBox="${vb}" width="100%" height="100%" style="display:block">${defs}${b}</svg>`;
const ART={runners_icon_bg:svg(bg+scan),runners_icon_fg:svg(scaled(car)),runners_icon_mono:svg(`<g fill="#fff">${scaled(mono)}</g>`)};
(async()=>{const b=await chromium.launch();const p=await b.newPage();const R='/home/claude/runners-dual-screen/app/src/main/res/';
 const shot=async(html,s,f)=>{await p.setViewportSize({width:s,height:s});await p.setContent(`<body style="margin:0;background:transparent">${html}`);await p.screenshot({path:f,omitBackground:true})};
 for(const[n,a]of Object.entries(ART))await shot(a,432,R+'drawable-nodpi/'+n+'.png');
 const flat=r=>`<div style="width:100vw;height:100vh;overflow:hidden;border-radius:${r}">${svg(bg+scaled(car)+scan,'18 18 72 72')}</div>`;
 await shot(flat('22%'),512,'/tmp/icon/icon512.png');
 await p.setViewportSize({width:1000,height:300});await p.setContent(`<body style="margin:0;background:#39424a;display:flex;gap:36px;align-items:center;justify-content:center;height:300px">${[['50%',200],['22%',200],['32%',96],['50%',48]].map(([r,s])=>`<div style="width:${s}px;height:${s}px;border-radius:${r};overflow:hidden">${svg(bg+scaled(car)+scan,'18 18 72 72')}</div>`).join('')}<div style="width:130px;height:130px;border-radius:50%;overflow:hidden;background:#24406b"><svg viewBox="18 18 72 72" fill="#c8dcff">${scaled(mono)}</svg></div>`);await p.screenshot({path:'/tmp/icon/sheet.png'});await b.close()})();
