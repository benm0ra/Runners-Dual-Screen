"use strict";
const $ = (q, r) => (r || document).querySelector(q);
const esc = t => String(t == null ? "" : t).replace(/[&<>"']/g, c => "&#" + c.charCodeAt(0) + ";");
const app = $("#app"), layer = $("#layer");
const KINDS = ["alpha", "prologue"], TITLE = { alpha: "Private Alpha", prologue: "Prologue" };
const isDash = location.hash === "#dash";
let N = JSON.parse(Native.state());          // what the phone side knows
let D = load();                               // what we remember
let tab = "performance", dashHere = false, part = "", expOpen = false, demo = 0, live = null, liveAt = 0, page = "", hudOff = false, closeSheet = null, importing = null;

function load() {
  let d = {};
  try { d = JSON.parse(Native.getData() || "{}"); } catch (e) {}
  d = Object.assign({ current: "alpha", tunes: {}, saved: [], drivers: [], memory: {}, good: {}, run: null, auto: null, find: null, dash: true, swap: false, log: [], memo: {}, custom: {} }, d);
  if (![0, 1, 2].includes(d.audio)) d.audio = d.music === false ? 1 : 0; // 0 everything, 1 without music, 2 silent
  delete d.music;
  for (const k of KINDS) { d.tunes[k] = Object.assign({}, DEFAULTS, d.tunes[k]); d.memory[k] = d.memory[k] || {}; }
  if (!d.modes) { d.modes = 1; if (!d.auto || d.auto.done) for (const k of KINDS) d.tunes[k] = fromOld(d.tunes[k]); } // once, when the five profiles became two modes
  return d;
}
/* A tune you made by hand is kept by itself, so trying a profile never loses it. */
function save() {
  for (const k of KINDS) if (profileName(D.tunes[k], D.saved) === "Custom") { D.custom[k] = Object.assign({}, D.tunes[k]); delete D.custom[k].extraArgs; delete D.custom[k].hud; }
  Native.setData(JSON.stringify(D));
}
const kept = () => { const c = D.custom[D.current]; return c && profileName(Object.assign({}, DEFAULTS, c), D.saved) === "Custom" ? c : null; };
const tune = () => D.tunes[D.current];
const build = k => N.builds[k || D.current];
const driverName = v => v === "turnip27.0.0" ? "Turnip 27" : v === "System" ? "AYN driver" : v;
const pLabel = s => s.resolution.split("x")[1] + "p";
function summary(s) {
  const cap = s.frameGen ? s.fps ? s.fps * 2 + " FPS generated" : "generated frames" : s.fps ? s.fps + " FPS cap" : "no cap";
  return profileName(s, D.saved) + ", " + pLabel(s) + ", " + cap;
}
function toast(t) { const e = $("#toast"); e.textContent = t; e.classList.add("show"); clearTimeout(toast.t); toast.t = setTimeout(() => e.classList.remove("show"), 2200); }

/* ---------- main screen ---------- */

const JA = { Resolution: "解像度", "Graphics driver": "ドライバ", "Graphics translator": "描画変換", "Frame cap": "フレーム上限", "CPU mode": "演算モード" };
const seg = (key, title, help, opts, tech) => `<div class="opt"><h3><span lang="ja">${JA[title]}</span>${title}${tech ? ` <small>${tech}</small>` : ""}</h3>${help ? `<p>${help}</p>` : ""}<div class="seg" role="group" aria-label="${title}">` +
  opts.map(([v, l, t]) => `<button data-key="${key}" data-val="${esc(v)}" aria-pressed="${String(tune()[key]) === String(v)}">${esc(l)}${t ? `<small>${esc(t)}</small>` : ""}</button>`).join("") + `</div></div>`;
const sw = (key, title, help, on, tech) => `<button class="sw" role="switch" data-sw="${key}" aria-checked="${!!on}"><span><b>${title}${tech ? ` <small>${tech}</small>` : ""}</b>${help ? `<small>${help}</small>` : ""}</span><i aria-hidden="true"><em>On</em><em>Off</em></i></button>`;

/* Parked under a tube light, seen from behind. Original drawings, not any real model. */
function car(kind, lit) {
  const a = kind === "alpha", lamp = x => `<circle class="lamp" cx="${x}" cy="118" r="15"/><circle class="bulb" cx="${x}" cy="118" r="6"/>`;
  const wing = a ? `<path class="shell" d="M58 60H342L336 71H64Z"/><path class="shell" d="M104 70H114V96H104ZM286 70H296V96H286Z"/>` : `<path class="shell" d="M84 88Q200 70 316 88L320 97H80Z"/>`;
  return `<svg class="car ${lit ? "" : "dark"}" viewBox="0 0 400 232" preserveAspectRatio="xMidYMax meet" aria-hidden="true"><defs>
    <linearGradient id="metal" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#87948b"/><stop offset=".3" stop-color="#36423b"/><stop offset="1" stop-color="#0d1210"/></linearGradient>
    <linearGradient id="trailL" x1="1" x2="0"><stop offset="0" stop-color="#ff2a22"/><stop offset="1" stop-color="#ff2a22" stop-opacity="0"/></linearGradient>
    <linearGradient id="trailR" x1="0" x2="1"><stop offset="0" stop-color="#ff2a22"/><stop offset="1" stop-color="#ff2a22" stop-opacity="0"/></linearGradient>
    <radialGradient id="bloom"><stop offset="0" stop-color="#ff3a30" stop-opacity=".75"/><stop offset="1" stop-color="#ff1a10" stop-opacity="0"/></radialGradient></defs>
    <ellipse cx="200" cy="216" rx="196" ry="15" fill="#000" opacity=".8"/>
    <path class="tyre" d="M34 158H98V214Q66 220 38 212ZM302 158H366L362 212Q334 220 302 214Z"/>
    <path fill="#070a09" d="M96 92L128 38Q200 26 272 38L304 92Z"/><path class="shell" d="M78 96L120 34Q200 18 280 34L322 96H304L268 43Q200 32 132 43L96 96Z"/><path fill="#c9e2d0" opacity=".13" d="M140 46Q170 41 200 40L168 92H112Z"/>${wing}
    <path class="shell" d="M40 104Q46 92 82 92H318Q354 92 360 104L380 150Q384 188 364 194H36Q16 188 20 150Z"/>
    <path fill="#060807" d="M46 98H354L362 138H38Z"/><path fill="#0a0e0c" d="M70 172H330L316 198H84Z"/><path stroke="#46534b" stroke-width="2" d="M130 174V196M165 174V197M235 174V197M270 174V196"/>
    <path stroke="#dfeee2" stroke-width="2" opacity=".5" fill="none" d="M44 101Q60 93 82 93H318Q342 93 356 101"/>
    ${[78, 116, 284, 322].map(lamp).join("")}<rect x="162" y="106" width="76" height="28" fill="#dfe6dc"/><text class="plate" x="200" y="127">XX XX</text>
    <ellipse cx="292" cy="190" rx="14" ry="9" fill="#030404" stroke="#7d8b82" stroke-width="3"/>
    ${lit ? `<g class="glow"><rect x="-240" y="112" width="318" height="5" fill="url(#trailL)"/><rect x="-160" y="121" width="238" height="3" fill="url(#trailL)"/><rect x="322" y="112" width="318" height="5" fill="url(#trailR)"/><rect x="322" y="121" width="238" height="3" fill="url(#trailR)"/>
    <ellipse cx="97" cy="118" rx="80" ry="56" fill="url(#bloom)"/><ellipse cx="303" cy="118" rx="80" ry="56" fill="url(#bloom)"/><ellipse cx="200" cy="216" rx="190" ry="13" fill="#b3120c" opacity=".42"/></g>` : ""}</svg>`;
}
const clock = () => new Date().toLocaleDateString("en", { weekday: "short" }) + " " + new Date().toLocaleTimeString("en-GB", { hour: "2-digit", minute: "2-digit" });
const goLabel = () => N.storage ? (build().path && build().ok ? "Launch " : "Import ") + TITLE[D.current] : "Allow file access";
/* ---------- sound ---------- */

const AUDIO = [["Music and sounds", "Sound is back on"], ["Sounds only", "Music off"], ["Silent", "All sound off"]];
/* Never while a game runs, because then its own sound is what matters. */
function sfx(name) { if (D.audio < 2 && !running() && !N.playing) Native.sfx(name); }
function audioTo(n) {
  D.audio = n; save(); render();
  if (n < 2) sfx("pick");
  toast(AUDIO[n][1]);
}
const audioButton = () => `<button class="mute" data-act="audio" aria-label="Sound: ${AUDIO[D.audio][0]}. Press to change."><svg viewBox="0 0 44 24" aria-hidden="true"><path d="M2 9h5l7-6v18l-7-6H2z"/>${D.audio === 2 ? `<path class="x" d="M20 7l10 10M30 7L20 17"/>` : `<path class="w" d="M18 8q4 4 0 8M22 5q7 7 0 14"/>${D.audio === 0 ? `<path d="M41 2v13a3.5 3 0 1 1-2-2.700V6l-6 1.500v10a3.500 3 0 1 1-2-2.700V5z"/>` : ""}`}</svg></button>`;

function sign() {
  const bay = k => {
    const b = build(k), sel = D.current === k;
    const sub = !b.path ? "Not imported yet" : !b.ok && N.storage ? "Files missing" : N.itch[k].update ? "Update ready" : sel ? summary(tune()) : "Parked";
    return `<button class="bay ${sel ? "sel" : ""}" data-build="${k}" aria-pressed="${sel}"><b>${TITLE[k]}</b><span>${esc(sub)}</span></button>`;
  };
  const ready = build().path && build().ok;
  return `<div class="room" aria-hidden="true"><i class="tube"></i><i class="floor"></i>${car(D.current, ready)}</div>
    <section class="tape" aria-label="Choose a build"><h1 class="vh">Runners Dual Screen</h1><div class="osd"><span class="clock">${clock()}</span>${audioButton()}<span>${N.battery.level}%</span></div>
    <div class="bays">${KINDS.map(bay).join("")}</div>
    <button class="go big" data-act="go">${goLabel()}</button></section>`;
}

const LINKS = [["discord", "Discord"], ["patreon", "Patreon"], ["steam", "Steam"], ["itch", "itch.io"], ["kickstarter", "Kickstarter"]];
const posts = () => { try { return JSON.parse(Native.news()); } catch (e) { return []; } };
const day = d => { const t = new Date(d); return isNaN(t) ? "" : t.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" }); };
/* Until a build is in, the first tab walks through getting one instead of offering tunes for nothing. */
const firstRun = () => !KINDS.some(k => build(k).path);
function steps() {
  const i = N.itch[D.current], at = N.storage ? 1 : 0;
  const step = (n, title, text, buttons) => `<li class="${n < at ? "done" : n === at ? "now" : ""}"${n === at ? ` aria-current="step"` : ""}><i aria-hidden="true">${n + 1}</i><div><h3>${title}${n < at ? " <small>Done</small>" : ""}</h3>${n < at ? "" : `<p class="note">${text}</p>`}${n === at ? `<div class="row">${buttons}</div>` : ""}</div></li>`;
  return `<ol class="steps">` +
    step(0, "Allow file access", "The app needs it to read your game files.", `<button class="btn main" data-act="storage">Allow file access</button>`) +
    step(1, "Bring in " + TITLE[D.current], N.itch.user ? esc(itchLine()) || "Your itch.io account is connected." : "Connect itch.io to download it here, or pick the zip or folder you already have.",
      (i.available ? `<button class="btn main" data-act="download">Download ${TITLE[D.current]}</button>` : N.itch.user ? "" : `<button class="btn main" data-act="connect">Connect itch.io</button>`) + `<button class="btn" data-act="files">Use my own files</button>`) +
    step(2, "Race", N.engine.ready ? "The car lights up when the game is ready to launch." : "The app is still setting itself up. You can bring in the game meanwhile.") + `</ol>`;
}
/* Fixes for a game that crashes or looks wrong. None of these is needed for a good run. */
const more = (s, now, good) => seg("driver", "Graphics driver", "Try AYN's own if the picture breaks.", [["turnip27.0.0", "Community", "Turnip 27"], ["System", "AYN's own", "System"], ...D.drivers.map(d => [d, "Added", d])]) +
  `<div class="row"><button class="btn" data-act="addDriver">Add a driver</button>${D.drivers.includes(s.driver) ? `<button class="btn" data-act="dropDriver">Forget ${esc(s.driver)}</button>` : ""}</div>` +
  seg("dxvk", "Graphics translator", "Try Older if the screen stays black.", [["2.3.1", "Newer", "2.3.1"], ["1.10.3", "Older", "1.10.3"], ...s.dxvk === "wined3d" ? [["wined3d", "Basic", "WineD3D"]] : []], "DXVK") +
  seg("preset", "CPU mode", "Safe is slowest. Extreme can crash after a while.", [["COMPATIBILITY", "Safe"], ["INTERMEDIATE", "Middle"], ["PERFORMANCE", "Fast"], ["EXTREME", "Extreme"]]) +
  sw("sharpen", "Sharpen", "Makes 480p and 540p look clearer for a small cost.", s.sharpen) +
  sw("bigCores", "Fast cores only", "Keeps the game off the slow battery-saving cores.", s.bigCores) +
  sw("lowLatency", "Quicker controls", "Queues fewer frames, so steering reacts sooner.", s.lowLatency) +
  sw("frameGen", "Frame generation", "Adds an in-between frame for each real one. Looks smoother, but steering reacts a little later.", s.frameGen) +
  sw("fastMemory", "Fast graphics memory", isTurnip(s) ? "May raise FPS. Turn it off if you see flickering or blocks." : "Only works with a Turnip driver.", s.fastMemory, "Turnip") +
  sw("threads", "Draw with more cores", "Edits one game setting and keeps a copy, so turning it off puts it back.", s.threads, "Threaded rendering") +
  sw("forceVulkan", "Direct graphics", "Skips the translator. Only works if the build includes Vulkan.", s.forceVulkan, "Vulkan") +
  sw("skipVideos", "Skip the game's videos", "For a build that sticks on its intro. Sets its video files aside and puts them back when you turn this off.", s.skipVideos) +
  sw("otherDecoder", "Other video decoder", "Try it if videos stay black.", s.otherDecoder, "FFmpeg") +
  sw("steady", "In step with the screen", "Try it if the picture tears or stays black.", s.steady, "FIFO") +
  sw("sound", "Sound", "Turn it off if the game crashes while starting.", s.sound) +
  `<div class="row" style="margin-top:12px"><button class="btn" data-act="args">${s.extraArgs ? "Launch options: " + esc(s.extraArgs) : "Add launch options"}</button></div>
  <div class="step"><h3>Tunes</h3><div class="row"><button class="btn" data-act="saveTune">Save current tune</button>${D.saved.some(p => p.name === now) ? `<button class="btn" data-act="deleteTune">Delete ${esc(now)}</button>` : ""}<button class="btn" data-act="share">Share tune</button><button class="btn" data-act="paste">Paste tune</button><button class="btn" data-act="toOther">Copy to ${TITLE[D.current === "alpha" ? "prologue" : "alpha"]}</button></div>
  ${good && JSON.stringify(good) !== JSON.stringify(s) ? `<div class="row"><button class="btn" data-act="lastGood">Go back to the last tune that ran well</button></div>` : ""}</div>`;
const PAGES = {
  performance() {
    if (firstRun()) return steps();
    const s = tune(), now = profileName(s, D.saved), good = D.good[D.current], mine = kept();
    const card = (p, i, own) => `<button class="prof" data-prof="${i}" data-mine="${own ? 1 : ""}" aria-pressed="${now === p.name}"><b>${esc(p.name)}</b><span>${esc(p.about || pLabel(p.set) + ", " + driverName(p.set.driver || s.driver))}</span></button>`;
    return PROFILES.map((p, i) => card(p, i)).join("") + D.saved.map((p, i) => card(p, i, true)).join("") +
      (mine ? `<button class="prof" data-prof="c" aria-pressed="${now === "Custom"}"><b>Custom</b><span>${esc("Your own settings, " + pLabel(mine) + ". Kept when you pick a mode")}</span></button>` : "") +
      seg("resolution", "Resolution", "The biggest difference to speed. Lower is faster.", [["854x480", "480p"], ["960x540", "540p"], ["1280x720", "720p"], ["1920x1080", "1080p"]]) +
      seg("fps", "Frame cap", "A steady 30 often feels better than a jumpy 45.", [[30, "30"], [40, "40"], [60, "60"], [0, "Off"]]) +
      sw("hud", "FPS counter", "", s.hud) +
      `<div class="step"><h3>Want more speed?</h3><p class="note">Lower the graphics in the game's own settings. The Thor's graphics chip is what holds it back, so this helps more than anything here. With lower graphics, 720p may hold 30 too.</p></div>` + autoPanel() +
      `<button class="fold" data-act="experimental" aria-expanded="${expOpen}"><span><b>More settings</b><small>Only if something is wrong, or to save and share tunes</small></span><svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path d="M4 8L12 17L20 8" fill="none" stroke="currentColor" stroke-width="3"/></svg></button>` + (expOpen ? more(s, now, good) : "");
  },
  news() {
    const list = posts();
    return `<button class="btn main join" data-link="discord">Join the Night-Runners Discord</button>` +
      (list.length ? list.map((n, i) => `<button class="post" data-post="${i}"><span>${esc(day(n.date))}, ${esc(n.from)}</span><b>${esc(n.title)}</b>${n.text ? `<small>${esc(n.text)}</small>` : ""}</button>`).join("")
        : `<p class="note" style="padding:14px 0">No posts loaded yet. Tap Refresh news when you're online.</p>`) +
      `<div class="row" style="margin-top:14px"><button class="btn" data-act="news">Refresh news</button></div>
      <div class="step"><h3>Support Night-Runners</h3><p class="note">Made by PLANET JEM. Runners Dual Screen is a fan project and isn't connected to them.</p><div class="links">${LINKS.slice(1).map(([k, l]) => `<button class="btn" data-link="${k}">${l}</button>`).join("")}</div></div>`;
  },
  setup() {
    const p = setupPart();
    return `<div class="seg parts" role="group" aria-label="Setup sections">${[["game", "Game"], ["saves", "Saves"], ["screens", "Screens"], ["help", "Help"]].map(([k, l]) => `<button data-part="${k}" aria-pressed="${p === k}">${l}</button>`).join("")}</div>` + updateCard() + SETUP[p]();
  }
};
/* After a bad run, Setup opens on Help. */
const setupPart = () => part || (N.storage && D.log[0] && /slow|glitch|crash/.test(D.log[0].res) ? "help" : "game");
const SETUP = {
  game() {
    const b = build();
    return `${N.storage ? "" : `<div class="step"><h3 class="bad">File access is off</h3><p class="note">Runners Dual Screen needs it to read your game files.</p><div class="row"><button class="btn main" data-act="storage">Allow file access</button></div></div>`}
      <div class="step"><h3>${TITLE[D.current]}</h3><p class="note">${b.path ? (b.ok || !N.storage ? `Unity ${esc(b.unity)}, ${esc(b.backend)}` : "The files are gone from where you imported them.") : "Not imported yet."}</p>
      ${N.itch[D.current].update ? `<p class="note">New on itch.io: ${esc(N.itch[D.current].name)}</p>` : ""}
      <div class="row">${N.itch[D.current].update ? `<button class="btn main" data-act="download">Update ${TITLE[D.current]}</button>` : ""}<button class="btn" data-act="import">Import a build</button>${b.path ? `<button class="btn" data-act="remove">Remove ${TITLE[D.current]}</button>` : ""}</div></div>
      <div class="step"><h3>itch.io</h3>${N.itch.user ? `<p class="note">Connected as ${esc(N.itch.user)}. ${esc(itchLine())}</p><div class="row">${N.itch[D.current].available && !N.itch[D.current].update ? `<button class="btn" data-act="download">Download ${TITLE[D.current]}</button>` : ""}<button class="btn" data-act="check">Check for updates</button><button class="btn" data-act="disconnect">Disconnect</button></div>`
        : `<p class="note">Connect your account to download builds and get updates here.</p><div class="row"><button class="btn" data-act="connect">Connect itch.io</button></div>`}</div>`;
  },
  saves() {
    const v = JSON.parse(Native.saves(D.current)), slots = v.slots || [], name = TITLE[D.current], free = slots.findIndex(s => !s.time) + 1;
    if (running() || N.playing || v.busy) return `<div class="step"><h3>${name} saves</h3><p class="note">${v.busy ? "Copying your saves." : "Quit the game to manage its saves."}</p></div>`;
    return `<div class="step"><h3>Save slots</h3><p class="note">Copies of your ${name} progress as the game last saved it. A race you haven't finished isn't included.</p>
      ${slots.map((s, i) => s.time ? `<button class="prof slot" data-slot="${i + 1}"><b>${esc(s.label || "Slot " + (i + 1))}</b><span>${esc(when(s.time))}</span></button>` : "").join("")}
      <div class="row">${free ? `<button class="btn main" data-slotnew="${free}">Save to a new slot</button>` : `<p class="note">All ten slots are full. Pick one to replace it.</p>`}</div></div>` +
      sw("autoBackup", "Back up after every run", "Keeps the last five on this Thor.", v.auto) + (v.autoNote ? `<p class="note bad">${esc(v.autoNote)}</p>` : "") +
      `<div class="step"><h3>Latest backup</h3><p class="note">${v.time ? esc(when(v.time)) + (/before-restore/.test(v.latest) ? ", made just before a restore." : ".") : "None yet."}</p>
      <div class="row"><button class="btn" data-save="backup">Back up now</button>${v.time ? `<button class="btn" data-save="restore">Restore it</button><button class="btn" data-save="export">Export it</button>` : ""}<button class="btn" data-save="import">Restore from a file</button></div></div>` + safeCard();
  },
  screens() {
    return (N.displays > 1 ? sw("dash", "Phone on the other screen", "Launch, switch tunes, read news, see your run log and keep notes there.", D.dash && !N.phoneClosed) + sw("swap", "Swap screens", "Plays the game on the phone's screen and moves the phone to the main one.", D.swap) + sw("mirror", "Cluster and map on the phone", "Copies a part of the game's picture to the phone while you drive. It takes a little speed, so leave it off if the game struggles.", D.mirror === true) : "") +
      `<div class="step"><h3>Menu sound</h3><p class="note">${N.track ? "The music is " + esc(N.track) + "." : "There's no music yet. Choose any song on your Thor."} It all stops when a game starts. Y on the controller switches too: once for no music, twice for silence, three times to bring it back.</p>
      <div class="seg" role="group" aria-label="Menu sound">${AUDIO.map(([l], i) => `<button data-audio="${i}" aria-pressed="${D.audio === i}">${l}</button>`).join("")}</div>
      <div class="row"><button class="btn" data-act="track">${N.track ? "Change track" : "Choose a track"}</button>${N.ownTrack && N.beat ? `<button class="btn" data-act="clearTrack">Use the built-in beat</button>` : ""}</div></div>`;
  },
  help() {
    return findPanel() + `<div class="step"><h3>If a build won't run well</h3><p class="note">Say what went wrong and get the next thing to try.</p><div class="row"><button class="btn main" data-act="rate">Get help with the last run</button></div></div>
      <div class="step"><h3>Ask someone else</h3><p class="note">The report lists your Thor, build and tune, plus the log of the last launch. It's also saved in RunnersDualScreen/logs.</p><div class="row"><button class="btn main" data-act="sendReport">Open on a computer</button><button class="btn" data-act="shareReport">Share report</button><button class="btn" data-act="report">Copy report</button></div></div>
      <div class="step"><h3>App version</h3><p class="note">${esc(N.update.current)}. ${N.update.version ? "Version " + esc(N.update.version) + " is available." : N.update.checked ? "No newer version when last checked, " + esc(when(N.update.checked)) + "." : "Not checked yet."}</p><div class="row"><button class="btn" data-act="updateCheck">Check for app updates</button></div></div>
      <div class="step"><h3>Advanced</h3><p class="note">Touch controls and other options live in the Winlator engine that runs the games.</p><div class="row"><button class="btn" data-act="engineSettings">Open engine settings</button></div></div>`;
  }
};

const when = t => new Date(t).toLocaleString([], { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
/* ---------- the copy outside the app ---------- */

const safeState = () => { try { return JSON.parse(Native.safe()); } catch (e) { return {}; } };
function safeCard() {
  const s = safeState(), text = s.found ? "An earlier install left a copy of its saves and tunes on this Thor." : !s.on ? "Allow file access and the app also keeps a copy where uninstalling can't delete it."
    : s.note ? s.note : "Your slots, backups, tunes and notes are also kept in " + (s.dir || "RunnersDualScreen/backup") + ", so they're still there if you uninstall the app.";
  return `<div class="step"><h3>If you uninstall</h3><p class="note${s.note && !s.found ? " bad" : ""}">${esc(text)}</p>${s.found ? `<div class="row"><button class="btn main" data-act="safeAsk">See what's there</button></div>` : !s.on ? `<div class="row"><button class="btn" data-act="storage">Allow file access</button></div>` : ""}</div>`;
}
/* After a reinstall: games are simply added again, and the rest is offered once. */
let safeAsked = false;
function welcomeBack() {
  if (isDash || !N.storage || N.busy || N.playing) return false;
  let games = [];
  try { games = JSON.parse(Native.findGames()); } catch (e) {}
  if (games.length) { D.current = games.includes(D.current) ? D.current : games[0]; save(); refresh(); toast("Found " + games.map(k => TITLE[k]).join(" and ") + " on this Thor"); }
  if (safeAsked || layer.classList.contains("open") && !$(".bar.engine", layer) || !safeState().found) return false; // setup carries on behind this
  safeAsked = true;
  ACT.safeAsk();
  return true;
}
function safeBack(error) {
  shut();
  if (error) return tell("Couldn't bring it back", error);
  const s = safeState();
  let drivers = null;
  try { drivers = JSON.parse(Native.drivers()); } catch (e) {}
  if (s.found) { let raw = {}; try { raw = JSON.parse(s.found.data); } catch (e) {} addBackup(D, cleanBackup(raw, drivers)); save(); }
  Native.safeDone(false);
  refresh();
  toast("Everything is back");
}

function saveWork(action, slot, label) { working({ restore: "Restoring", import: "Restoring", export: "Exporting" }[action] || "Saving"); Native.saveAction(D.current, action, slot || 0, label || ""); }
const replaceSave = (from, go) => choose("Replace your current progress?", "Your " + TITLE[D.current] + " progress is swapped for " + from + ". What you have now is backed up first.", ["Keep what I have", "Replace it"], i => { if (i) go(); });
function slotMenu(n) {
  const s = JSON.parse(Native.saves(D.current)).slots[n - 1], name = s.label || "Slot " + n;
  choose(name, when(s.time), ["Restore", "Export", "Overwrite", "Cancel"], i => {
    if (i === 0) replaceSave(name, () => saveWork("restore", n));
    if (i === 1) saveWork("export", n);
    if (i === 2) choose("Overwrite " + name + "?", "The copy in this slot is replaced with your progress now. This can't be undone.", ["Keep it", "Overwrite"], j => { if (j) saveWork("backup", n, s.label); });
  });
}

function updateCard() {
  const u = N.update;
  return !u.version ? "" : `<div class="step"><h3>Version ${esc(u.version)} is out</h3><p class="note">${u.ready ? "It's downloaded and checked. Your games, tunes and saves stay as they are." : "You have " + esc(u.current) + "."}</p><div class="row"><button class="btn main" data-act="update">${u.ready ? "Install it" : "Update the app"}</button></div></div>`;
}
function updateInstall() {
  const r = Native.updateInstall();
  // "allow" means Android's settings page is open now, "later" that the launcher isn't in front. Both carry on when the person comes back.
  if (r && r !== "allow" && r !== "later") tell("Couldn't install the update", r);
}

function itchLine() {
  const i = N.itch[D.current], size = i.size ? ", " + (i.size / 1e9).toFixed(1) + " GB" : "";
  if (i.note) return i.note;
  if (!i.available) return "";
  if (i.same) return "You have the latest " + TITLE[D.current] + ".";
  return "Latest: " + i.name + ", " + String(i.date).slice(0, 10) + size + "." + (build().path && !i.update ? " You imported yours by hand, so compare the names yourself." : "");
}
function connect() {
  sheet(`<h2>Connect itch.io</h2><div class="scroll"><p>1. Open itch.io and sign in. Tap Generate new API key, then copy it.</p><p>2. Come back here and paste it.</p><p class="note">The app never sees your password. The key stays encrypted on this Thor, and you can delete it on itch.io at any time. Keep it private, because it gives access to your account.</p></div><div class="row"><button class="btn main" data-s="open">Open itch.io</button><button class="btn" data-s="paste">Paste key</button><button class="btn" data-s="x">Cancel</button></div>`);
  layer.onpick = i => {
    if (i === "open") return Native.open("keys");
    if (i === "x") return shut();
    working("Connecting to itch.io"); Native.itchConnect();
  };
}
function working(t) { sheet(`<h2>${esc(t)}</h2><p class="note">This takes a few seconds.</p>`, null); }

function render() {
  document.body.classList.toggle("lcdon", isDash || dashHere);
  Native.music(!isDash && D.audio === 0 && (!dashHere || demo > 0));
  if (isDash || dashHere) return renderDash();
  const keep = $(".body") && $(".body").scrollTop, page = app.scrollTop, f = focusKey();
  const newest = (posts()[0] || {}).url || "";
  if (tab === "news" && newest && D.seen !== newest) { D.seen = newest; save(); }
  const fresh = newest && D.seen !== newest;
  app.className = render.build && render.build !== D.current ? "cut" : "";
  render.build = D.current;
  const names = { performance: firstRun() ? "Start" : "Performance", news: "News", setup: "Setup" };
  app.innerHTML = sign() + `<main class="side"><div class="tabs" role="tablist">` +
    Object.entries(names).map(([k, l]) => `<button role="tab" id="tab-${k}" aria-controls="panel" data-tab="${k}" aria-selected="${tab === k}">${l}${k === "news" && fresh ? `<u aria-label="new posts"></u>` : k === "setup" && N.update.version ? `<u aria-label="app update"></u>` : ""}</button>`).join("") +
    `</div><div class="body" id="panel" role="tabpanel" aria-labelledby="tab-${tab}"><h2 class="vh">${names[tab]}</h2>${PAGES[tab]()}</div></main>`;
  if (render.tab === tab) { $(".body").scrollTop = keep || 0; }
  app.scrollTop = page; edges();
  render.tab = tab;
  if (f) { const e = $(f); if (e) { e.focus({ preventScroll: true }); mark(); } }
}
/* Fades whichever edge has more to scroll to. */
function edges() { const b = $(".side .body"); if (b) { b.classList.toggle("up", b.scrollTop > 4); b.classList.toggle("down", b.scrollTop + b.clientHeight < b.scrollHeight - 4); } }
document.addEventListener("scroll", edges, true);
window.addEventListener("resize", edges);
document.fonts.ready.then(edges);
/* The page is rebuilt after each change, so find the same button again to keep controller focus. */
function focusKey() {
  const e = document.activeElement;
  if (!e || !app.contains(e) || !e.dataset) return "";
  const parts = Object.keys(e.dataset).map(k => `[data-${k}="${CSS.escape(e.dataset[k])}"]`);
  return parts.length ? parts.join("") : "";
}

/* ---------- dashboard ---------- */

const POLAR = (r, v) => { const a = (150 + 240 * v) * Math.PI / 180; return [(240 + r * Math.cos(a)).toFixed(1), (165 + r * Math.sin(a)).toFixed(1)]; };
const arc = (r, a, b) => `M${POLAR(r, a)}A${r} ${r} 0 ${(b - a) * 240 > 180 ? 1 : 0} 1 ${POLAR(r, b)}`;
/* Speed and RPM from the game mod, or the demo. Drawn once per rev limit, then only the moving parts change. */
function drawCluster(t) {
  const top = Math.ceil(t.maxRpm / 1000), box = $(".cluster");
  if (!box || +box.dataset.top !== top) {
    let marks = "";
    for (let i = 0; i <= top; i++) {
      const [x1, y1] = POLAR(140, i / top), [x2, y2] = POLAR(122, i / top), [x, y] = POLAR(103, i / top), red = i * 1000 >= t.maxRpm * .9;
      marks += `<path d="M${x1} ${y1}L${x2} ${y2}" stroke="${red ? "#ff5a52" : "#39ff88"}" stroke-width="5"/><text x="${x}" y="${+y + 6}" font-size="17" font-weight="700">${i}</text>`;
    }
    app.className = "dash hud";
    app.innerHTML = `<div class="cluster" data-top="${top}"><svg viewBox="70 10 340 255" role="img" aria-label="Car cluster"><path d="${arc(149, 0, 1)}" stroke="#2a1230" stroke-width="8" fill="none"/><path d="${arc(149, t.maxRpm * .9 / 1000 / top, 1)}" stroke="#ff2a22" stroke-width="8" fill="none"/>${marks}
      <path id="rev" stroke="#ff3fd0" stroke-width="8" fill="none"/><path id="needle" stroke="#ff2a22" stroke-width="7" stroke-linecap="round"/>
      <text id="spd" x="240" y="188" font-size="72" font-weight="800"></text><text x="240" y="210" font-size="16" font-weight="600">km/h</text><text id="gear" x="240" y="252" font-size="34" font-weight="800"></text></svg></div>
      <p class="note" id="foot"></p><div class="row"><button class="btn" data-act="phone">Back to the phone</button>${isDash ? "" : `<button class="btn" data-act="closeDash">Back</button>`}</div>`;
    renderDash.last = "";
  }
  const v = Math.min(1, t.rpm / 1000 / top);
  $("#rev").setAttribute("d", arc(149, 0, Math.max(.001, v)));
  $("#needle").setAttribute("d", `M${POLAR(90, v)}L${POLAR(140, v)}`);
  $("#spd").textContent = Math.round(t.speed);
  $("#gear").textContent = t.gear < 0 ? "R" : t.gear === 0 ? "N" : t.gear;
  const foot = (demo ? "Demo, not live data. " : "") + `Battery ${N.battery.level}%, ${N.battery.temp.toFixed(0)}°C`;
  if ($("#foot").textContent !== foot) $("#foot").textContent = foot;
}
function runDemo() {
  if (!demo) return;
  const t = (Date.now() - demo) / 1000 % 24, g = Math.min(6, 1 + Math.floor(t / 3)), into = Math.min(1, (t - (g - 1) * 3) / 3);
  const out = t > 18, rpm = out ? 7800 - (t - 18) * 1000 : 3600 + into * 4600;
  drawCluster({ speed: out ? 262 - (t - 18) * 30 : (g - 1 + into) * 43.5, rpm, maxRpm: 9000, gear: g });
  requestAnimationFrame(runDemo);
}

const mm = m => m >= 60 ? Math.floor(m / 60) + "h " + String(m % 60).padStart(2, "0") : m + " min";
const running = () => !!(D.run && D.run.on);
/* A guess from how much this run has used so far, so it waits ten minutes before saying anything. */
function batteryLeft(mins) {
  const used = D.run.level - N.battery.level;
  return N.battery.charging || mins < 10 || used < 1 ? "" : "about " + mm(Math.round(N.battery.level / used * mins / 5) * 5) + " left";
}
const MARK = { good: "Ran well", slow: "Too slow", glitch: "Broken picture", crash: "Crashed" };
const away = isDash ? `<button class="btn" data-act="closeDash">Put the phone away</button>` : "";
/* Part of the game's own picture on the phone. Off until it's turned on in Setup, and only copied while this page is open. */
const VIEWS = { cluster: "Cluster", map: "Map" };
let still = null; // the still being cut: { src, box }
const view = () => D.view === "map" ? "map" : "cluster", areaOf = () => (D.areas || {})[view()];
const canMirror = () => isDash && D.mirror === true && running() && !D.run.auto && !finding();
function mirrorSync() {
  const e = $("#mirror"), a = areaOf();
  if (!e || !a || !canMirror() || layer.classList.contains("open")) { if (mirrorSync.on) Native.mirrorOff(); mirrorSync.on = false; return; }
  const r = e.getBoundingClientRect(), k = devicePixelRatio;
  mirrorSync.on = true;
  Native.mirror(JSON.stringify({ at: [r.left, r.top, r.width, r.height].map(v => Math.round(v * k)), part: a }));
}
function livePage() {
  const what = VIEWS[view()].toLowerCase();
  if (still) return `<p>Drag a box around the ${what}.</p><div id="pick"><img src="${still.src}" alt="The game right now" draggable="false"><i></i></div><div class="picks"><button class="btn call" data-act="mirrorUse">Use this part</button><button class="btn" data-act="mirrorCancel">Cancel</button></div>`;
  return `<div class="picks">${Object.keys(VIEWS).map(k => `<button class="btn" data-view="${k}" aria-pressed="${view() === k}">${VIEWS[k]}</button>`).join("")}</div>` +
    (areaOf() ? `<div id="mirror"></div><button class="btn" data-act="mirrorPick">Choose another part</button>`
      : `<p class="say">"What's it say?"</p><p>Drive until you see the ${what} in the game. Then press the button and drag a box around it. You only do this once.</p><button class="btn call" data-act="mirrorPick">Choose the ${what}</button>`);
}
document.addEventListener("pointerdown", e => {
  const p = e.target.closest && e.target.closest("#pick");
  if (!p || !still) return;
  const r = p.getBoundingClientRect(), at = v => [Math.min(1, Math.max(0, (v.clientX - r.left) / r.width)), Math.min(1, Math.max(0, (v.clientY - r.top) / r.height))], from = at(e);
  const move = v => {
    const to = at(v), b = still.box = [Math.min(from[0], to[0]), Math.min(from[1], to[1]), Math.abs(to[0] - from[0]), Math.abs(to[1] - from[1])];
    $("i", p).style.cssText = `display:block;left:${b[0] * 100}%;top:${b[1] * 100}%;width:${b[2] * 100}%;height:${b[3] * 100}%`;
  };
  const up = () => { removeEventListener("pointermove", move); removeEventListener("pointerup", up); removeEventListener("pointercancel", up); };
  addEventListener("pointermove", move); addEventListener("pointerup", up); addEventListener("pointercancel", up);
});

const PHONE = {
  live: livePage,
  home() {
    if (finding()) return findPage();
    const s = tune(), n = posts()[0], now = profileName(s, D.saved), quick = PROFILES.map((p, i) => [p, i, ""]).concat(kept() ? [[{ name: "Custom" }, "c", ""]] : [], D.saved.map((p, i) => [p, i, 1])).slice(0, 6);
    return `<h1>${TITLE[D.current]}</h1><p>${esc(summary(s))}</p>${N.itch[D.current].update ? `<p class="hot">Update ready. It's under Setup on the other screen.</p>` : ""}
      <div class="picks">${KINDS.map(k => `<button class="btn" data-build="${k}" aria-pressed="${D.current === k}">${TITLE[k]}</button>`).join("")}</div>
      ${isDash && Native.hasMain() && !running() ? `<button class="btn call" data-act="phoneGo">${goLabel()}</button>` : ""}
      <div class="picks three">${quick.map(([p, i, mine]) => `<button class="btn" data-prof="${i}" data-mine="${mine}" aria-pressed="${now === p.name}">${esc(p.name)}</button>`).join("")}</div>
      ${n ? `<button class="mail" data-post="0"><b>${esc(n.title)}</b></button>` : ""}`;
  },
  run() {
    const b = N.battery;
    if (finding()) return findPage();
    if (!running()) {
      const l = D.log[0];
      return `<h1>Parked</h1><div class="gauges"><div><b>${b.level}%</b><span>${b.charging ? "Charging" : "Battery"}</span></div><div><b>${b.temp.toFixed(0)}°C</b><span>Battery heat</span></div></div>
        ${l ? `<div class="entry"><b>Last run: ${TITLE[l.k]}, ${mm(l.mins)}</b><span>${MARK[l.res] || "Not rated"}, ${Math.round(l.hot)}°C peak</span></div>` : `<p>Start a game and this turns into its timer.</p>`}
        <div class="entry"><p>The car cluster needs a game mod that isn't made yet.</p></div><button class="btn" data-act="demo">Preview the cluster</button>${away}`;
    }
    if (D.run.auto) return testPage();
    const mins = Math.max(0, Math.floor((Date.now() - D.run.at) / 60000)), left = batteryLeft(mins);
    return `<h1>${TITLE[D.run.kind]}</h1><p>${esc(summary(D.run.settings || tune()))}</p>${D.find && D.find.got && !D.find.told ? `<p class="hot">These settings work, so they're saved.</p>` : ""}
      <div class="gauges"><div><b>${mm(mins)}</b><span>This run</span></div><div><b>${b.temp.toFixed(0)}°C</b><span>${b.temp >= 43 ? "Running hot, turn up the fan" : "Battery heat"}</span></div></div>
      ${left ? `<p>Battery ${left}.</p>` : ""}<p class="say">"How's it running?"</p>${runButtons()}${away}`;
  },
  log() {
    return `<h1>Runs</h1>` + (D.log.length ? D.log.map(l => `<div class="entry"><b>${TITLE[l.k]}, ${mm(l.mins)}</b><span>${esc(day(l.at))}. ${esc(l.tune)}. ${MARK[l.res] || "Not rated"}${l.used > 0 ? ", used " + l.used + "% battery" : ""}, ${Math.round(l.hot)}°C peak</span></div>`).join("") : `<p>Every race gets logged here with its tune, time, heat and battery use, so you can see which tune ran best.</p>${isDash && Native.hasMain() && !running() ? `<button class="btn call" data-act="phoneGo">${goLabel()}</button>` : ""}`);
  },
  memo() { return `<h1>${TITLE[D.current]} memo</h1><button class="memo" data-act="memo" aria-label="Edit memo">${esc(D.memo[D.current] || "Tap to write. Parts to buy, gear ratios, who to race next.")}</button>`; }
};
function renderDash() {
  if (demo || (live && Date.now() - liveAt < 3000 && page === "run" && !hudOff)) return;
  if (still && page === "live" && $("#pick")) return; // don't redraw under a finger
  D = load();
  if (page === "live" && !canMirror()) page = "run";
  if (!PHONE[page]) page = running() ? (canMirror() && areaOf() ? "live" : "run") : "home";
  if (running() && (N.battery.temp > D.run.hot || Date.now() - (D.run.seen || 0) > 60000)) { D.run.hot = Math.max(D.run.hot, N.battery.temp); D.run.seen = Date.now(); save(); }
  const b = N.battery, html = `<div class="phone"><div class="pbar"><i class="sig"><u></u><u></u><u></u><u></u></i><span>${clock()}</span><span>${b.level}%${b.charging ? " +" : ""}</span></div>
    <div class="lcd">${PHONE[page]()}</div>
    <div class="keys">${[["home", "Home"], ["run", "Run"], ...(canMirror() ? [["live", "Live"]] : []), ["log", "Log"], ["memo", "Memo"]].map(([k, l]) => `<button data-page="${k}" aria-pressed="${page === k}">${l}</button>`).join("")}${isDash ? "" : `<button data-act="closeDash">Back</button>`}</div></div>`;
  app.className = "dash";
  if (html !== renderDash.last || !$(".phone")) {
    const f = focusKey(), y = $(".lcd") && renderDash.page === page ? $(".lcd").scrollTop : 0;
    app.innerHTML = renderDash.last = html;
    $(".lcd").scrollTop = y; renderDash.page = page;
    if (f && $(f)) $(f).focus();
  }
  mirrorSync();
}
/* Files the finished run in the log. */
function endRun(fresh) {
  if (!running()) return;
  const r = D.run, end = fresh && r.seen && Date.now() - r.seen > 180000 ? r.seen : Date.now(); // if the app was killed, trust the last minute we saw
  r.on = false;
  if (end - r.at > 8000 && !r.find) D.log = [{ k: r.kind, at: r.at, mins: Math.floor((end - r.at) / 60000), tune: r.auto ? "Auto Tune test" : summary(r.settings || D.tunes[r.kind]), res: r.res || "", used: r.level - N.battery.level, hot: Math.max(r.hot, N.battery.temp) }].concat(D.log.filter(l => l.at !== r.at)).slice(0, 30); // one line per run, however often you leave it and go back
  save();
}
const runButtons = () => `<div class="runs"><button class="btn" data-run="good">Runs well</button><button class="btn" data-run="slow">Too slow</button><button class="btn" data-run="glitch">Picture is broken</button><button class="btn" data-run="crash">Crashed or stuck</button></div>`;

/* ---------- sheets ---------- */

function sheet(html, onClose) {
  layer.innerHTML = `<div class="sheet" role="dialog" aria-modal="true">${html}</div>`;
  const name = $("h2,.say", layer);
  if (name) layer.firstChild.setAttribute("aria-label", name.textContent);
  layer.classList.add("open");
  closeSheet = onClose === undefined ? shut : onClose;
  if (isDash) mirrorSync();
  const e = $("input,textarea,.scroll button,.main,button", layer);
  if (e) { e.focus(); mark(); }
}
function shut() { layer.classList.remove("open"); layer.innerHTML = ""; closeSheet = null; Native.setEditing(false); if (isDash) mirrorSync(); }
function tell(title, text) { sheet(`<h2>${esc(title)}</h2><p>${esc(text)}</p><div class="row"><button class="btn main" data-s="0">OK</button></div>`); layer.onpick = shut; }
function choose(title, text, labels, then) {
  sheet(`<h2>${esc(title)}</h2>${text ? `<p>${esc(text)}</p>` : ""}<div class="row">${labels.map((l, i) => `<button class="btn ${i ? "" : "main"}" data-s="${i}">${esc(l)}</button>`).join("")}</div>`);
  layer.onpick = i => { shut(); then(+i); };
}
function ask(title, text, value, mode, then, long) {
  sheet(`<h2>${esc(title)}</h2><p class="note">${esc(text)}</p>${long ? `<textarea rows="4" maxlength="1500" aria-label="${esc(title)}">${esc(value)}</textarea>` : `<input value="${esc(value)}" inputmode="${mode}" maxlength="120" aria-label="${esc(title)}">`}<div class="row"><button class="btn main" data-s="0">Save</button><button class="btn" data-s="1">Cancel</button></div>`);
  const input = $("input,textarea", layer);
  Native.setEditing(true);
  setTimeout(() => input.focus(), 250); // the phone window needs a moment to accept typing
  input.onkeydown = e => { if (e.key === "Enter" && !long) layer.onpick(0); };
  layer.onpick = i => { const v = input.value.trim(); shut(); if (+i === 0) then(v); };
}

/* ---------- importing ---------- */

function startImport() {
  if (N.busy) return progress();
  if (!N.storage) return Native.askStorage();
  const get = N.itch.user && N.itch[D.current].available;
  choose("Import a build", "", [get ? "Download " + TITLE[D.current] : "Get it from itch.io", "Zip file", "Extracted folder", "Cancel"], i => {
    if (i === 0) get ? ACT.download() : N.itch.user ? tell("Not available yet", itchLine() || "Check for updates under Setup first.") : connect();
    else if (i < 3) browse("", i === 1 ? "zip" : "folder");
  });
}
function browse(path, mode) {
  const r = JSON.parse(Native.list(path, mode));
  sheet(`<h2>${esc(r.name)}</h2><div class="scroll">${r.items.map((f, i) => `<button class="file ${f.dir ? "dir" : ""}" data-s="${i}">${esc(f.name)}</button>`).join("") || ""}${r.empty ? `<p class="note">${{ zip: "No zips or folders here.", driver: "No zips or folders here.", audio: "No songs or folders here.", folder: "No folders in here." }[mode]}</p>` : ""}</div>
    <div class="row">${mode !== "folder" ? "" : `<button class="btn main" data-s="use">Use this folder</button>`}<button class="btn" data-s="x">Cancel</button></div>`);
  layer.onpick = i => {
    if (i === "x") return shut();
    if (i === "use") return checked(JSON.parse(Native.inspect(r.path, false)), r.path, false);
    const f = r.items[+i];
    if (f.dir) return browse(f.path, mode);
    if (mode === "driver") {
      const id = Native.installDriver(f.path);
      shut();
      if (!id) return tell("Not a driver", "Pick an Adreno driver .zip, for example a Turnip build.");
      if (!D.drivers.includes(id)) D.drivers.push(id);
      tune().driver = id; changed();
      return toast("Driver installed");
    }
    if (mode === "audio") { const err = Native.setTrack(f.path); shut(); if (err) return tell("Can't use this track", err); D.audio = 0; save(); refresh(); return toast("Menu track set"); }
    checked(JSON.parse(Native.inspect(f.path, true)), f.path, true);
  };
}
function checked(info, path, zip) {
  shut();
  if (info.error) return tell("Can't import this", info.error);
  const go = kind => {
    const run = () => { importing = kind; if (zip) progress(); Native.importBuild(path, kind, zip); };
    if (zip && build(kind).path) choose("Replace " + TITLE[kind] + "?", "The new files replace the copy you imported before. Your tune stays the same.", ["Replace", "Cancel"], i => { if (!i) run(); });
    else run();
  };
  info.kind ? go(info.kind) : choose("Which build is this?", "", [TITLE.alpha, TITLE.prologue], i => go(KINDS[i]));
}
function progress() {
  sheet(`<h2 id="pw">Importing ${importing ? TITLE[importing] : "your build"}</h2><div class="bar"><i></i></div><p id="pt" class="note">Starting. Keep the app open.</p><div class="row"><button class="btn" data-s="0">Stop</button></div>`, null);
  layer.onpick = () => { Native.cancelImport(); $("#pt").textContent = "Stopping"; };
}

/* ---------- first run ---------- */

function engineSheet() {
  const e = N.engine;
  if (e.ready) return;
  if (e.error) {
    sheet(`<h2>Setup stopped</h2><p>${esc(e.error)}</p><div class="row"><button class="btn main" data-s="0">Try again</button><button class="btn" data-s="1">Later</button></div>`);
    layer.onpick = i => { shut(); if (+i === 0) beginSetup(); };
    return;
  }
  sheet(`<p class="say">"Give me a minute, I'm warming it up."</p><p class="note">Setting up the part that runs the game. This happens once and takes a few minutes. Keep the app open.</p><div class="bar engine"><i style="width:${Math.max(2, e.progress)}%"></i></div><div class="row"><button class="btn" data-s="0">Hide</button></div>`);
  layer.onpick = shut;
}
function beginSetup() { Native.setUpEngine(); N.engine = { ready: false, progress: 0, error: "" }; engineSheet(); }

/* ---------- launching and learning ---------- */

/* test is "auto" for an Auto Tune test and "find" for one try of the search. */
function go(test) {
  if (Date.now() - go.at < 2000) return; // a second press while it starts
  if (test !== "find" && D.find && D.find.on) { D.find.on = false; save(); } // launching by hand ends a search
  if (N.busy) return progress();
  if (!N.engine.ready) return engineSheet();
  if (!build().path || !build().ok) return startImport();
  go.at = Date.now();
  sfx("launch");
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) return start(test);
  const c = $("#card"), lines = ["Don't lift.", "No traffic tonight.", "One more run.", "Lights off."];
  c.textContent = lines[Math.floor(Math.random() * lines.length)];
  c.className = "on";
  setTimeout(() => start(test), 650);
  setTimeout(() => { c.className = ""; }, 1500);
}
function start(test) {
  if (test === "find") { D = load(); if (!finding()) return render(); D.current = D.find.kind; }
  const o = outcome(), back = test === "find" && o.live && findLast(D.find); // back to a try that's still open
  const same = !test && o.live && D.run && !D.run.auto && D.run.kind === D.current && String(D.run.at) === String(o.run); // or to a game that is
  const at = back ? +back.run : same ? D.run.at : Date.now();
  const before = D.run, t = test === "find" ? back || findNext(D.find, String(at)) : null;
  if (test === "find" && !t) return findOver();
  const s = t ? findTune(D.find, t) : test ? autoTune(D.auto) : same ? D.run.settings || tune() : tune(), more = { runId: String(at), ask: !test, judge: !!t && D.find.stuck, back: !!(back || same) };
  if (same) Object.assign(D.run, { on: true, asked: false });
  else D.run = { kind: D.current, at, asked: false, on: true, level: N.battery.level, hot: N.battery.temp, settings: Object.assign({}, s) };
  if (t) { D.run.find = true; more.try = findTitle() + ": " + t.text; }
  else if (test) more.sampleId = D.run.auto = D.auto.id = String(at);
  save();
  const err = Native.launch(D.current, JSON.stringify(Object.assign({}, s, more)), D.dash && !N.phoneClosed, D.swap);
  if (err === "dash") { dashHere = true; page = "run"; render(); }
  else if (err) { go.at = 0; D.run = before; if (t) { D.find.tries.pop(); D.find.on = false; } save(); render(); tell("Couldn't start the game", err); }
}
/* ---------- finding settings that work ---------- */

const finding = () => !!(D.find && D.find.on);
const findTitle = () => "Try " + D.find.tries.length + " of " + findCount(D.find);
const outcome = () => { try { return JSON.parse(Native.outcome() || "{}"); } catch (e) { return {}; } };
const cap = t => t.charAt(0).toUpperCase() + t.slice(1);
const TRIED = { works: "Works", failed: "Didn't work", stopped: "Stopped", unsure: "Closed early", cut: "Interrupted" };
const findWhat = "It starts the game again and again with different settings, up to 8 times, and stops at the first that runs. Each try takes one to three minutes. Your own settings are kept, and you can stop at any time.";
function findPanel() {
  const f = D.find && D.find.kind === D.current ? D.find : null, b = build(), on = finding() && f;
  if (!b.path || !b.ok) return "";
  const list = f && f.tries.length ? `<ol class="tests">${f.tries.map(t => `<li class="${t.res === "failed" ? "out" : ""}"><b>${esc(cap(t.text))}</b><span>${TRIED[t.res] || "Trying"}</span></li>`).join("")}</ol>` : "";
  return `<div class="step"><h3>If the game won't start${on ? ` <small>${f.tries.length ? findTitle() : "Starting"}</small>` : ""}</h3><p class="note">${on ? "Looking for settings that work." : f && f.got ? "Found settings that work, and they're in use." : f && f.tries.length ? "The last search found nothing that works. Copy report lists every try." : "The app can look for settings that work by itself. " + findWhat}</p>${list}
    <div class="row">${on ? `<button class="btn main" data-act="findGo">Carry on</button><button class="btn" data-act="findStop">Stop looking</button>` : `<button class="btn main" data-act="find">${list ? "Search again" : "Find settings that work"}</button>${f && f.got ? `<button class="btn" data-act="findUndo">Put my old settings back</button>` : ""}`}</div></div>`;
}
/* On the phone during the whole search. */
function findPage() {
  const f = D.find, t = findLast(f), o = running() ? outcome() : {}, stop = `<button class="btn" data-act="findStop">Stop looking</button>`;
  const now = !t ? "Starting the first try." : t.res || o.state === "failed" ? "That didn't work. Trying the next one." : o.state === "stopped" ? "Stopping." : o.ready ? "Look at the game. Is it working?" : o.drawn ? f.stuck ? "It shows something. Give it a moment." : "It drew something. Checking that it keeps running." : "Waiting for the first picture" + (o.secs ? ", " + o.secs + " seconds so far." : ".");
  return `<h1>${t ? findTitle() : "Looking"}</h1><p>${t ? esc(cap(t.text)) : ""}</p><p class="say">"Let me try a few things."</p><p>${now}</p><p>The game may open and close a few times. ${f.stuck ? "After each try the app asks whether it works." : "You don't need to do anything."}</p>${o.ready ? `<div class="picks"><button class="btn" data-act="findYes">Yes, keep these</button><button class="btn" data-act="findNo">No, try the next</button></div>` : ""}${stop}`;
}
function findStart(stuck) {
  let drivers = [];
  try { drivers = JSON.parse(Native.drivers()); } catch (e) {}
  D.find = findNew(D.current, tune(), drivers, stuck, Native.videos(D.current));
  save(); render(); go("find");
}
let findTimer = 0;
const findHush = () => { clearInterval(findTimer); findTimer = 0; };
/* Says what comes next and goes on by itself, so nobody has to stay with it. */
function findNextSheet() {
  const f = D.find, next = f.tries.length < FIND_MAX && findList(f).find(x => !f.tries.some(t => t.id === x.id)), last = findLast(f);
  if (!next) return findOver();
  let left = 6;
  const count = () => "Starting in " + left + " seconds.";
  sheet(`<h2>Try ${f.tries.length + 1} of ${findCount(f)}</h2><p>${esc(cap(next.text))}.</p><p class="note">${esc(last && last.why ? "Last try: " + last.why + " " : "")}<span id="left">${count()}</span></p><div class="row"><button class="btn main" data-s="0">Try it now</button><button class="btn" data-s="1">Stop looking</button></div>`, () => layer.onpick(1));
  layer.onpick = i => { findHush(); shut(); D = load(); if (+i === 0) finding() ? go("find") : render(); else ACT.findStop(); };
  findHush();
  findTimer = setInterval(() => { if (--left > 0) $("#left").textContent = count(); else layer.onpick(0); }, 1000);
}
/* Back from a try, or the app was opened in the middle of a search. */
function findReturn() {
  const f = D.find, o = outcome();
  if (D.run && D.run.find) D.run.asked = true;
  D.current = f.kind; tab = "setup"; part = "help";
  let res = f.tries.length ? findTake(f, o) : "cut";
  if (f.stop && res !== "works") { res = "stopped"; f.on = false; } // Stop counts, even if the try failed by itself in the same moment
  save(); render();
  if (res === "works") return findWorked(true);
  if (res === "failed") return findNextSheet();
  if (res === "stopped") return findStopped();
  if (res === "unsure") return choose("Did the game show up?", "It drew something, then it was closed. The settings were: " + findLast(f).text + ".", ["Yes, keep these settings", "No, try the next ones", "Stop looking"], i => {
    if (i === 2) return ACT.findStop();
    findSay(D.find, i === 0); save();
    i === 0 ? findWorked(true) : findNextSheet();
  });
  // The game is still open behind this, or the app was closed in the middle.
  choose(o.live ? "The game is still open" : "The search was interrupted", o.live ? "The app is still trying settings in it." : f.tries.length + " of " + findCount(f) + " tried so far.", [o.live ? "Go back to it" : "Carry on", "Stop looking"], i => {
    if (i) return ACT.findStop();
    D = load();
    if (!o.live && f.tries.length) { findSay(D.find, false, "The app was closed during this try."); save(); } // on to the next, in case this one closed it
    go("find");
  });
}
/* Keeps the settings. The game may still be running, so the talking waits until it's closed. */
function findWorked(back) {
  const f = D.find, k = f.kind;
  if (!f.kept) {
    const s = findKeep(f), set = Object.assign({}, s);
    delete set.extraArgs; delete set.hud;
    f.kept = true;
    D.tunes[k] = s; D.good[k] = Object.assign({}, s); D.memory[k].last = null;
    D.saved = D.saved.filter(p => p.name !== "Found to work" && !same(s, p.set)); D.saved.unshift({ name: "Found to work", set });
    if (D.run && D.run.find) D.run.find = false;
  }
  if (back) { f.told = true; tidyVideos(); }
  save(); render();
  if (back) choose("Found settings that work", TITLE[k] + " ran with this: " + findLast(f).text + ". It's in use now, and saved under Performance. These settings are safe but slow, so Auto Tune is a good next step.", ["Launch", "Auto Tune", "It got stuck", "Close"], i => { if (i === 0) go(); if (i === 1) { tab = "performance"; render(); ACT.autoStart(); } if (i === 2) findStart(true); });
}
/* Videos that a try set aside go back, unless the build's own settings skip them. */
const tidyVideos = () => { for (const k of KINDS) Native.tidyVideos(k, !!D.tunes[k].skipVideos); };
function findOver() {
  const n = D.find.tries.length;
  D.find.on = false; save(); tidyVideos(); render();
  choose("None of them worked", "The game didn't run with any of the " + n + " sets of settings. Your own settings are as they were. Copy the report and send it for help. It lists every try and what went wrong.", ["Copy report", "Close"], i => { if (!i) report(); });
}
function findStopped() { tidyVideos(); tell("Search stopped", "Your own settings are as they were. You can start again under Setup, Help."); }
/* A normal launch that never drew anything. Returns false when that isn't what happened. */
function startFailed() {
  const o = outcome(), r = D.run;
  if (!r || r.auto || r.find || String(r.at) !== String(o.run) || !(o.state === "failed" || o.state === "stopped" && o.secs >= 20)) return false;
  r.asked = true; r.res = "crash";
  if (D.log[0] && D.log[0].at === r.at) D.log[0].res = "crash";
  D.current = r.kind;
  save(); render();
  if (o.find) { findStart(); return true; }
  choose("The game didn't start", (o.why || "It was closed after " + o.secs + " seconds, before it drew anything.") + " The app can look for settings that work. " + findWhat, ["Find settings that work", "Copy report", "Close"], i => { if (i === 0) findStart(); if (i === 1) report(); });
  return true;
}
/* ---------- Auto Tune ---------- */

const speedOf = r => r.crashed ? "crashed" : Math.round(r.fps) + " FPS, dips to " + r.low;
function autoPanel() {
  const a = D.auto && D.auto.kind === D.current ? D.auto : null;
  if (!a) return `<div class="step"><h3>Auto Tune</h3><p class="note">Drive a few short tests and the app finds the best settings for you. Each test changes one thing, measures a minute of driving, and keeps only what helps.</p><div class="row"><button class="btn main" data-act="autoStart">Start Auto Tune</button></div></div>`;
  const list = a.runs.length ? `<ol class="tests">${a.runs.map(r => `<li class="${r.kept ? "" : "out"}"><b>${esc(r.text)}</b><span>${speedOf(r)}${r.kept ? "" : ". Undone"}</span></li>`).join("")}</ol>` : "";
  if (a.done) return `<div class="step"><h3>Auto Tune <small>Done</small></h3><p class="note">${autoVerdict(a)}</p>${list}<div class="row"><button class="btn" data-act="autoStart">Run it again</button></div></div>`;
  return `<div class="step"><h3>Auto Tune <small>Test ${a.runs.length + 1}, aiming for ${a.target} FPS</small></h3><p class="note">Next: ${esc(a.trying.text)}. Drive the same road each time, so the tests compare fairly.</p>${list}<div class="row"><button class="btn main" data-act="autoGo">Launch test ${a.runs.length + 1}</button><button class="btn" data-act="autoStop">Stop</button></div></div>`;
}
function autoVerdict(a) {
  if (!a.best) return "The game didn't get through the first test, so nothing was changed. Get it running first, then try again.";
  const s = autoResult(a);
  return holds(a.best, a.target) ? "It holds " + a.target + " FPS at " + pLabel(s) + "." : "It can't hold " + a.target + " FPS. The best was " + speedOf(a.best) + ", so it's capped at " + s.fps + ". Lowering the graphics in the game's own menu may help.";
}
/* On the phone while a test runs. */
function testPage() {
  const s = JSON.parse(Native.sample() || "{}"), a = D.auto || {}, head = `<h1>Test ${(a.runs || []).length + 1}</h1><p>${esc((a.trying || {}).text)}</p>`;
  if (s.state === "done") return head + `<div class="gauges"><div><b>${Math.round(s.fps)}</b><span>FPS average</span></div><div><b>${s.low}</b><span>Dips to</span></div></div><p>Save in the game if you need to. Quitting loses anything it hasn't saved.</p><button class="btn call" data-act="quitGame">Quit and continue</button>`;
  if (s.state === "measuring") return head + `<div class="gauges"><div><b>${s.now}</b><span>FPS now</span></div><div><b>${s.left}</b><span>Seconds left</span></div></div><p class="say">"Keep your foot in it."</p><p>A loading screen starts the minute again.</p>`;
  if (s.state === "settling") return head + `<p class="say">"Here we go."</p><p>Keep driving. Measuring starts in a few seconds.</p>`;
  return head + (s.state === "ready" ? `<p>Get on the road first. Then tap Start and drive for a minute.</p><button class="btn call" data-act="sampleStart">Start measuring</button>` : `<p>Waiting for the game to load.</p>`) + `<button class="btn" data-act="quitGame">Quit the game</button>`;
}
/* Back from a test. */
function autoReturn() {
  const a = D.auto, r = D.run;
  r.asked = true;
  if (!a || a.done || a.id !== r.auto) return save();
  const s = JSON.parse(Native.sample() || "{}"), text = a.trying.text;
  D.current = a.kind; tab = "performance";
  if (s.id === a.id && s.state === "done") { const kept = autoTake(a, s); return autoNextSheet(text, Math.round(s.fps) + " FPS on average, dipping to " + s.low + (a.runs.length < 2 ? ". The next tests are compared with this." : kept ? ". That helped, so it stays." : ". That didn't help, so it's undone.")); }
  save(); render();
  choose("That test has no result", "It needs a full minute of driving after you tap Start. What happened?", ["I quit early, try again", "It crashed or got stuck", "Stop Auto Tune"], i => {
    if (i === 0) return go("auto");
    if (i === 2) return ACT.autoStop();
    const m = D.memory[a.kind], id = D.auto.trying.id;
    autoCrash(D.auto);
    if (id !== "base") m.bad = (m.bad || []).concat(id);
    autoNextSheet(text, "That crashed, so it's undone and won't be tried again.");
  });
}
function autoNextSheet(title, text) {
  const a = D.auto;
  if (a.done) return autoFinish();
  save(); render();
  choose(title, text + " Next: " + a.trying.text + ".", ["Launch test " + (a.runs.length + 1), "Later", "Stop Auto Tune"], i => { if (i === 0) go("auto"); if (i === 2) ACT.autoStop(); });
}
function autoFinish() {
  const a = D.auto;
  a.done = true;
  if (a.best) {
    const s = autoResult(a), set = Object.assign({}, s);
    delete set.extraArgs; delete set.hud;
    D.tunes[a.kind] = s; D.good[a.kind] = Object.assign({}, s); D.memory[a.kind].last = null;
    D.saved = D.saved.filter(p => p.name !== "Auto Tune" && !same(s, p.set)); D.saved.unshift({ name: "Auto Tune", set });
  }
  save(); render();
  choose("Auto Tune is done", autoVerdict(a) + (a.best ? " It's in use now, and saved under Performance as Auto Tune." : ""), a.best ? ["Launch", "Close"] : ["Copy report", "Close"], i => { if (!i) a.best ? go() : report(); });
}

function askRun() {
  if (finding()) return findReturn();
  if (D.run && D.find && D.find.got && !D.find.told) { D.run.asked = true; return findWorked(true); }
  if (startFailed()) return;
  if (D.run && D.run.auto) return autoReturn();
  if (D.run) { D.run.asked = true; save(); }
  const kind = D.run ? D.run.kind : D.current;
  if (kind !== D.current) { D.current = kind; save(); }
  render();
  sheet(`<p class="say">"So, how did it run?"</p><p class="note">${TITLE[kind]}. Pick one and the launcher suggests what to change.</p>${runButtons()}<div class="row"><button class="btn" data-s="0">Skip</button></div>`);
  layer.onpick = shut;
}
function rated(result) {
  D = load();
  const k = D.run ? D.run.kind : D.current, m = D.memory[k], s = D.tunes[k];
  shut();
  if (D.run) { D.run.asked = true; D.run.res = result; if (D.log[0] && D.log[0].at === D.run.at) D.log[0].res = result; }
  if (result === "good") {
    D.good[k] = Object.assign({}, D.run && D.run.kind === k && D.run.settings || s);
    m.last = null;
    save(); render();
    return toast("Saved as a tune that runs well");
  }
  const a = advise(result, s, m);
  save();
  if (!a) return choose(result === "slow" ? "That's every speed setting" : "Nothing left to try here", result === "slow" ? "Lower the graphics in the game's own menu next. A report helps with finding more." : "Copy a report and send it for help.", ["Copy report", "Close"], i => { if (!i) report(); });
  choose(a.text, result === "slow" ? "This is the next best thing to try. If it causes problems, say so after the next run and it's undone." : "Try this, then launch again.", [isDash || dashHere ? "Use next time" : "Apply and launch", "Apply only", "Not now", "Find settings that work"].filter((l, i) => !((isDash || dashHere) && (i === 1 || i === 3) || i === 3 && result !== "crash")), i => {
    const dash = isDash || dashHere;
    if (i === 3) return ACT.find();
    if (i === (dash ? 1 : 2)) return;
    const s = D.tunes[k], m = D.memory[k]; // the page may have reloaded its data while the question was open
    if (a.undo) { m.bad = (m.bad || []).concat(a.id); m.last = null; }
    else m.last = result === "slow" ? { id: a.id, before: pick(s, Object.keys(a.set)) } : null;
    Object.assign(s, a.set);
    save(); render();
    if (!dash && i === 0) go(); else toast("Changed for the next launch");
  });
}
function reportText() { try { return Native.report(D.current, JSON.stringify(tune())); } catch (e) { return "The report couldn't be made: " + e; } }
function report() { try { Native.copy(reportText()); toast("Report copied"); } catch (e) { ACT.sendReport(); } }

/* ---------- actions ---------- */

const changed = () => { D.memory[D.current].last = null; save(); tidyVideos(); render(); };
const ACT = {
  mirrorPick() { Native.mirrorOff(); mirrorSync.on = false; Native.mirrorShot(); },
  mirrorUse() {
    const b = still && still.box;
    if (!b || b[2] < .03 || b[3] < .03) return toast("Drag a box first");
    D.areas = Object.assign({}, D.areas, { [view()]: b.map(v => +v.toFixed(4)) });
    still = null; $("#pick").remove(); save(); renderDash();
  },
  mirrorCancel() { still = null; $("#pick").remove(); renderDash(); },
  audio() { audioTo((D.audio + 1) % 3); }, clearTrack() { Native.clearTrack(); refresh(); toast("Built-in beat is back"); },
  safeAsk() {
    const f = safeState().found;
    if (!f) return render();
    let d = {};
    try { d = cleanBackup(JSON.parse(f.data)); } catch (e) { d = cleanBackup({}); }
    const list = KINDS.filter(k => f.saves[k]).map(k => TITLE[k] + " progress from " + when(f.saves[k])), n = d.saved.length;
    list.push(n ? n + (n === 1 ? " saved tune" : " saved tunes") + ", your settings, run log and notes" : "Your settings, run log and notes");
    sheet(`<h2>Welcome back</h2><p>This is still on your Thor from before:</p><ul class="found">${list.map(t => `<li>${esc(t)}</li>`).join("")}</ul><p class="note">Connect itch.io again yourself, because its key is never copied.</p><div class="row"><button class="btn main" data-s="0">Bring it back</button><button class="btn" data-s="1">Start fresh</button></div>`);
    layer.onpick = i => {
      shut();
      if (+i === 0) { working("Bringing everything back"); return Native.safeBring(); }
      choose("Start fresh?", "The old copy isn't deleted. It moves to a folder next to it called backup-old.", ["Bring it back", "Start fresh"], j => { if (j) { Native.safeDone(true); render(); } else { working("Bringing everything back"); Native.safeBring(); } });
    };
  },
  share() { Native.copy(tuneToText(profileName(tune(), D.saved), tune())); toast("Tune copied"); },
  shareReport() { let err; try { err = Native.share(reportText()); } catch (e) { err = String(e); } if (err) tell("Couldn't share the report", err + " Try Open on a computer instead."); },
  sendReport() {
    const r = JSON.parse(Native.serve(reportText()));
    if (r.error) return tell("Can't show the report", r.error);
    sheet(`<h2>Open this on your computer</h2><p>Type it into the browser of a computer or phone on the same Wi-Fi:</p><p class="addr">${esc(r.url.replace("http://", ""))}</p><p>Then press Copy it all there, and paste it where you need it.</p><p class="note">It works until you press Done, for 15 minutes at most.</p><div class="row"><button class="btn main" data-s="0">Done</button></div>`, () => { Native.serveStop(); shut(); });
    layer.onpick = () => { Native.serveStop(); shut(); };
  },
  connect, check() { working("Checking itch.io"); Native.itchCheck(false); },
  disconnect() { choose("Disconnect itch.io?", "This removes the key from this Thor. To cancel the key itself, delete it on itch.io.", ["Disconnect", "Keep it"], i => { if (!i) { Native.itchDisconnect(); refresh(); } }); },
  download() {
    if (N.busy) return progress();
    if (!N.storage) return Native.askStorage();
    const k = D.current, i = N.itch[k];
    choose((build(k).path ? "Update " : "Download ") + TITLE[k] + "?", i.name + (i.size ? ", " + (i.size / 1e9).toFixed(1) + " GB" : "") + ". Use Wi-Fi and keep the app open. " + (build(k).path ? "Your current copy stays until the new one is ready." : "If it stops, it carries on from where it was."), ["Download", "Not now"], n => { if (!n) { importing = k; progress(); Native.itchDownload(k); } });
  },
  autoStart() {
    if (running() || N.playing) return toast("Quit the game first");
    choose("What should it aim for?", "Each test takes about three minutes with loading, and most cars need three to six. Plug in if you can, because tests run without a cap.", ["Steady 30", "40", "60", "Cancel"], i => {
      if (i > 2) return;
      D.auto = autoNew(D.current, tune(), [30, 40, 60][i], D.memory[D.current].bad);
      save(); render(); go("auto");
    });
  },
  find() {
    if (running() || N.playing) return toast("Quit the game first");
    choose("What happens when you launch it?", findWhat + " If it shows something but sticks, the app asks you after each try.", ["Nothing shows up", "It shows something but sticks", "Cancel"], i => { if (i < 2) findStart(i === 1); });
  },
  findGo() { D = load(); finding() ? findReturn() : render(); },
  findStop() {
    findHush();
    D = load();
    if (outcome().live) { if (D.find) { D.find.stop = true; save(); } Native.stopTry(); return toast("Closing the game"); } // the rest happens when the app is back
    if (D.find) D.find.on = false;
    save(); render();
    if (!isDash) findStopped(); else toast("Search stopped");
  },
  findYes() { Native.answer(true); toast("Saving these settings"); }, findNo() { Native.answer(false); toast("Trying the next ones"); },
  findUndo() { D.tunes[D.current] = Object.assign({}, DEFAULTS, D.find.orig); D.find = null; changed(); toast("Your old settings are back"); },
  autoGo() { go("auto"); },
  autoStop() { if (!D.auto) return; if (D.auto.runs.some(r => r.kept)) return autoFinish(); D.auto = null; save(); render(); toast("Auto Tune stopped"); },
  sampleStart() { Native.sampleStart(); renderDash(); }, quitGame() { Native.quitGame(); toast("Closing the game"); },
  updateCheck() { working("Checking GitHub"); Native.updateCheck(false); },
  update() {
    const u = N.update;
    if (N.busy) return progress();
    if (running() || N.playing) return toast("Quit the game first");
    if (u.ready) return updateInstall();
    sheet(`<h2>Update to ${esc(u.version)}?</h2><div class="scroll">${u.notes ? u.notes.split("\n").map(l => `<p>${esc(l)}</p>`).join("") : ""}<p class="note">${Math.round(u.size / 1e6)} MB from this app's GitHub page. Use Wi-Fi and keep the app open. Your games, tunes and saves stay as they are.</p></div><div class="row"><button class="btn main" data-s="0">Download</button><button class="btn" data-s="1">Not now</button></div>`);
    layer.onpick = i => { shut(); if (+i === 0) { importing = null; progress(); $("#pw").textContent = "Downloading the update"; Native.updateDownload(); } };
  },
  go() { go(); },
  paste() {
    const t = textToTune(Native.paste());
    if (!t) return tell("No tune to paste", "Copy a tune that someone shared from Runners Dual Screen, then try again.");
    choose("Use " + t.name + "?", pLabel(Object.assign({}, tune(), t.set)) + ", " + driverName(t.set.driver || tune().driver), ["Use it", "Cancel"], i => { if (!i) { Object.assign(tune(), t.set); if (t.set.driver && !/^(turnip27\.0\.0|System)$/.test(t.set.driver) && !D.drivers.includes(t.set.driver)) D.drivers.push(t.set.driver); changed(); } });
  },
  saveTune() {
    ask("Save current tune", "Give it a name. It includes the driver.", "", "text", v => {
      if (!v) return;
      const p = { name: v.slice(0, 30), set: Object.assign({}, tune()) };
      delete p.set.extraArgs; delete p.set.hud;
      if (PROFILES.some(x => x.name.toLowerCase() === v.toLowerCase())) return tell("That name is taken", "Pick a different name from the built-in modes.");
      D.saved = D.saved.filter(x => x.name !== p.name && !same(tune(), x.set)); D.saved.unshift(p); save(); render(); toast("Tune saved");
    });
  },
  deleteTune() { const n = profileName(tune(), D.saved); choose("Delete " + n + "?", "Your current settings don't change.", ["Delete", "Cancel"], i => { if (!i) { D.saved = D.saved.filter(p => p.name !== n); save(); render(); } }); },
  toOther() { const o = D.current === "alpha" ? "prologue" : "alpha"; D.tunes[o] = Object.assign({}, tune()); D.memory[o].last = null; save(); toast("Copied to " + TITLE[o]); },
  lastGood() { D.tunes[D.current] = Object.assign({}, DEFAULTS, D.good[D.current]); changed(); },
  addDriver() { N.storage ? browse("", "driver") : Native.askStorage(); },
  dropDriver() { D.drivers = D.drivers.filter(d => d !== tune().driver); tune().driver = DEFAULTS.driver; changed(); },
  args() { ask("Launch options", "Extra Unity command-line options, for example -force-d3d11.", tune().extraArgs, "text", v => { tune().extraArgs = v; changed(); }); },
  import: startImport, files: startImport, experimental() { expOpen = !expOpen; render(); const e = $(".fold"); if (expOpen) e.scrollIntoView({ block: "start" }); }, storage() { Native.askStorage(); }, engineSettings() { Native.engineSettings(); }, report, rate: askRun,
  remove() { choose("Remove " + TITLE[D.current] + "?", build().ours ? "This deletes the unpacked game files. Your original zip isn't touched." : "This takes it off the list. The folder you picked isn't touched.", ["Remove", "Keep it"], i => { if (!i) { Native.remove(D.current); refresh(); } }); },
  track() { N.storage ? browse("", "audio") : Native.askStorage(); },
  news() { Native.newsFetch(); toast("Checking for news"); },
  demo() { demo = Date.now(); if (!isDash) { dashHere = true; Native.music(D.audio === 0); } runDemo(); },
  phone() { demo = 0; hudOff = true; renderDash.last = ""; if (!isDash && !running()) { dashHere = false; return render(); } renderDash(); },
  phoneGo() { Native.toMain("go"); },
  memo() { ask("Memo for " + TITLE[D.current], "Parts, gear ratios, who to race next.", D.memo[D.current] || "", "text", v => { D.memo[D.current] = v; save(); render(); }, true); },
  closeDash() { demo = 0; if (isDash) Native.close(); else { endRun(); page = ""; dashHere = false; renderDash.last = ""; render(); } }
};
function refresh() { N = JSON.parse(Native.state()); render(); }

document.addEventListener("click", e => {
  const b = e.target.closest("button");
  if (!b) return;
  const d = b.dataset;
  if (d.act !== "go" && d.act !== "audio" && d.audio === undefined) sfx(isDash || dashHere ? "beep" : d.tab || d.part ? "shift" : "pick"); // the others have their own
  if (d.run) return rated(d.run);
  if (d.s !== undefined && layer.contains(b)) return layer.onpick(d.s);
  if (d.view) { D.view = d.view; save(); return renderDash(); }
  if (d.page) { still = null; page = d.page; hudOff = false; return renderDash(); }
  if (d.build) { D.current = d.build; save(); return render(); }
  if (d.tab) { tab = d.tab; return render(); }
  if (d.part) { part = d.part; $(".body").scrollTop = 0; return render(); }
  if (d.prof) { Object.assign(tune(), d.prof === "c" ? kept() : (d.mine ? D.saved : PROFILES)[+d.prof].set); return changed(); }
  if (d.slot) return slotMenu(+d.slot);
  if (d.slotnew) return ask("Save to a new slot", "Give it a name you'll recognise.", "", "text", v => saveWork("backup", +d.slotnew, v));
  if (d.save === "restore" || d.save === "import") return replaceSave(d.save === "import" ? "the file you pick" : "the latest backup", () => saveWork(d.save));
  if (d.save) return saveWork(d.save);
  if (d.sw === "autoBackup") return Native.saveAction(D.current, b.getAttribute("aria-checked") === "true" ? "disable" : "enable", 0, "");
  if (d.key) { tune()[d.key] = d.key === "fps" ? +d.val : d.val; return changed(); }
  if (d.audio) return audioTo(+d.audio);
  if (d.sw === "dash") { D.dash = !(D.dash && !N.phoneClosed); save(); Native.companion(D.dash, true); N.phoneClosed = false; return render(); }
  if (d.sw === "mirror") { D.mirror = !D.mirror; save(); render(); return D.mirror ? toast("Look for Live on the phone while you play") : undefined; }
  if (d.sw === "swap") { D.swap = !D.swap; save(); return render(); }
  if (d.sw) { tune()[d.sw] = !tune()[d.sw]; return changed(); }
  if (d.post) return Native.newsOpen(posts()[+d.post].url);
  if (d.link) return Native.open(d.link);
  if (d.act) ACT[d.act]();
});

/* ---------- controller ---------- */

function focusables() { return [...(layer.classList.contains("open") ? layer : document).querySelectorAll("button,input,textarea")].filter(e => e.offsetParent !== null || getComputedStyle(e).position === "fixed"); }
function nav(dir) {
  document.body.classList.add("pad");
  const all = focusables(), cur = document.activeElement;
  if (!all.includes(cur)) { const first = $(".go") && all.includes($(".go")) ? $(".go") : all[0]; if (first) first.focus(); return; }
  const a = cur.getBoundingClientRect(), ax = (a.left + a.right) / 2, ay = (a.top + a.bottom) / 2;
  let best = null, score = 1e9;
  for (const e of all) {
    if (e === cur) continue;
    const r = e.getBoundingClientRect(), x = (r.left + r.right) / 2, y = (r.top + r.bottom) / 2;
    const v = dir === "up" || dir === "down", sign = dir === "up" || dir === "left" ? -1 : 1;
    const ahead = (v ? y - ay : x - ax) * sign;
    if (ahead < 4) continue;
    // Distance off to the side counts from the nearest edge, so wide rows are easy to land on.
    const side = v ? Math.max(0, r.left - a.right, a.left - r.right) : Math.max(0, r.top - a.bottom, a.top - r.bottom);
    const cost = ahead + side * 4 + (v ? Math.abs(x - ax) : Math.abs(y - ay)) * .2;
    if (cost < score) { score = cost; best = e; }
  }
  if (best) { sfx("move"); best.focus({ preventScroll: true }); best.scrollIntoView({ block: "nearest" }); }
}
/* The browser hides :focus while Android's focus is on the other screen, so mark the chosen control ourselves. */
function mark() { const o = $(".cur"), e = document.activeElement; if (o && o !== e) o.classList.remove("cur"); if (e && e !== document.body) e.classList.add("cur"); }
function pad(key) { press(key); mark(); }
function press(key) {
  if (["up", "down", "left", "right"].includes(key)) return nav(key);
  if (key === "y") return ACT.audio();
  if (key === "a") { const e = document.activeElement; if (focusables().includes(e)) /INPUT|TEXTAREA/.test(e.tagName) ? layer.onpick(0) : e.click(); else nav("down"); return; }
  if (layer.classList.contains("open") || isDash || dashHere) return;
  if (key === "l1" || key === "r1") { const t = Object.keys(PAGES); tab = t[(t.indexOf(tab) + (key === "r1" ? 1 : t.length - 1)) % t.length]; render(); $(`[data-tab=${tab}]`).focus(); sfx("shift"); }
}
document.addEventListener("pointerdown", () => document.body.classList.remove("pad"));

/* ---------- messages from Android ---------- */

window.onNative = (type, data) => {
  if (type === "pad") return pad(data);
  if (type === "back") {
    if (layer.classList.contains("open") || dashHere) sfx("back");
    if (layer.classList.contains("open")) { if (closeSheet) closeSheet(); return; }
    if (dashHere) return ACT.closeDash();
    return Native.close();
  }
  if (type === "sync") {
    const was = running();
    D = load(); N = JSON.parse(Native.state());
    if (isDash && was !== running()) { page = ""; hudOff = false; demo = 0; }
    if (findTimer && !finding()) { findHush(); shut(); render(); return findStopped(); } // stopped on the phone
    if (!layer.classList.contains("open") || isDash) render();
    return;
  }
  if (type === "outcome") { // a try works, and the game is still running
    D = load();
    if (finding() && findLast(D.find) && findTake(D.find, outcome()) === "works") findWorked(false);
    return;
  }
  if (type === "mirrorShot") { if (page !== "live") return; still = { src: data, box: null }; const e = $("#pick"); if (e) e.remove(); return renderDash(); }
  if (type === "mirrorError") { mirrorSync.on = false; const e = $("#mirror"); if (e) e.textContent = data; else toast(data); return; }
  if (type === "phoneClosed") { refresh(); return toast("Phone put away. Turn it on again under Setup"); }
  if (type === "cmd") { if (data === "go" && !layer.classList.contains("open")) go(); return; }
  if (type === "car") { if (!isDash && !dashHere) return; demo = 0; live = data; liveAt = Date.now(); if (page === "run" && !hudOff) drawCluster(data); return; }
  if (type === "engine") {
    const bar = $(".bar.engine i", layer), was = N.engine.ready;
    N = JSON.parse(Native.state());
    if (N.engine.ready) { if (bar) shut(); render(); if (!running() && !finding() && welcomeBack()) return; return was ? undefined : toast("Ready to race"); }
    if (N.engine.error) return engineSheet();
    if (bar) bar.style.width = Math.max(2, N.engine.progress) + "%";
    return;
  }
  if (type === "progress") {
    const i = $(".bar:not(.engine) i", layer);
    if (!i && $(".bar.engine", layer)) return;
    if (!i) return progress();
    if (data.what) $("#pw").textContent = / update$/.test(data.what) ? data.what : data.what + " " + (importing ? TITLE[importing] : "your build");
    i.style.width = (data.total ? data.done / data.total * 100 : 0) + "%";
    $("#pt").textContent = (data.done / 1e9).toFixed(1) + " of " + (data.total / 1e9).toFixed(1) + " GB. Keep the app open.";
    return;
  }
  if (type === "itch") { shut(); refresh(); return data ? tell("itch.io", data) : toast(N.itch.alpha.update || N.itch.prologue.update ? "Update ready" : "itch.io is up to date"); }
  if (type === "news") { N = JSON.parse(Native.state()); if (!layer.classList.contains("open") && !dashHere) render(); if (data && tab === "news") toast(data); return; }
  if (type === "update") { shut(); refresh(); return data ? tell("Couldn't check for updates", data) : N.update.version ? ACT.update() : toast("You have the latest version"); }
  if (type === "updateQuiet") { const had = N.update.version; N = JSON.parse(Native.state()); if (!layer.classList.contains("open") && !dashHere) render(); if (N.update.version && !had) toast("Version " + N.update.version + " is out. See Setup"); return; }
  if (type === "updateError") { shut(); refresh(); return data ? tell("The update stopped", data) : toast("Update stopped. It carries on from here next time"); }
  if (type === "updateReady") { shut(); refresh(); return updateInstall(); }
  if (type === "safe") return safeBack(data);
  if (type === "saves") { if ($(".sheet", layer) && !$("#pw", layer)) shut(); refresh(); return data ? tell("Saves", data) : undefined; }
  if (type === "itchQuiet") { if (!layer.classList.contains("open")) refresh(); return; }
  if (type === "imported") { importing = null; shut(); D.current = data; save(); render.build = "none"; refresh(); return toast(TITLE[data] + " imported"); }
  if (type === "importError") { importing = null; shut(); refresh(); return data ? tell("Import failed", data) : toast("Import stopped"); }
  if (type === "resume") {
    go.at = 0;
    D = load(); N = JSON.parse(Native.state());
    if (!N.busy && $("#pw", layer)) shut();
    if (!isDash && Native.updateWaiting()) { render(); return updateInstall(); }
    if (!running() && !finding() && welcomeBack()) return;
    if (!isDash && !dashHere) endRun();
    if (!isDash && D.dash && N.displays > 1) Native.companion(true, false); // it closes when you leave for another app
    render();
    if (!isDash && !dashHere && D.run && !D.run.asked && (Date.now() - D.run.at > 8000 || /failed|stopped/.test(outcome().state)) && !layer.classList.contains("open")) askRun();
    else if (!isDash && finding()) setTimeout(() => { if (finding() && !findTimer && !outcome().live && !layer.classList.contains("open")) askRun(); }, 8000); // the game never opened
  }
};
setInterval(() => { if ((isDash || dashHere) && page === "run" && running() && (D.run.auto || D.run.find) && !layer.classList.contains("open")) renderDash(); }, 1000);
if (isDash) setInterval(refresh, 10000); else setInterval(() => { if (dashHere) refresh(); }, 10000);
render();
if (N.busy && !isDash) progress();
if (N.itch.user && !isDash && !N.busy && Date.now() - N.itch.checked > 6 * 3600e3) Native.itchCheck(true);
if (!isDash && !N.busy && Date.now() - N.update.checked > 6 * 3600e3) Native.updateCheck(true);
if (!isDash && D.version !== N.update.current) { if (D.version) toast("Updated to " + N.update.current); D.version = N.update.current; save(); }
if (!isDash && !N.update.version) Native.updateTidy();
if (!isDash && Date.now() - N.newsAt > 3600e3) Native.newsFetch();
setInterval(() => { const c = $(".clock"); if (c && c.textContent !== clock()) c.textContent = clock(); }, 5000);
if (!isDash && Native.updateWaiting()) setTimeout(updateInstall, 2500); // Android closed the app when installs were allowed. Let it finish starting first
else if (!isDash && D.dash && N.displays > 1) Native.companion(true, false);
if (!isDash && !N.engine.ready) N.engine.progress < 0 ? beginSetup() : engineSheet();
/* Quitting a game restarts the app, so a run that was still going is over by the time this loads. */
if (!isDash && !N.playing && !finding()) tidyVideos();
if (!isDash && !N.playing && (running() || finding())) {
  endRun(true); render();
  if (N.engine.ready && !N.busy && (finding() || !D.run.asked && (Date.now() - D.run.at > 8000 || outcome().state === "failed"))) askRun();
}
if (!running() && !finding()) welcomeBack();
