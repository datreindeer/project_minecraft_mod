// Server dashboard: follows the server from boot to stop (/api/state), polls /api/* every 2 s and draws Overview, Players, Tribes, NPC Tribes and the live map. No libraries.
"use strict";

const $ = id => document.getElementById(id);
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
const cap = s => s ? s[0].toUpperCase() + s.slice(1) : "";
const fmt = (n, d = 0) => n == null || isNaN(n) ? "—" : Number(n).toLocaleString("en-GB", { minimumFractionDigits: d, maximumFractionDigits: d });
/** "minecraft:oak_log" to "Oak log". */
const pretty = id => cap(String(id ?? "").replace(/^[^:]*:/, "").replace(/[_/.]/g, " "));
/** Assigns HTML only when it changed, so the 2 s refresh keeps keyboard focus and hover on unchanged rows and cards. */
const setHTML = (el, html) => { if (el._html !== html) { el._html = html; el.innerHTML = html; } };
/** Tribe colours go into CSS and canvas styles: accept only #rrggbb, anything else becomes ash. */
const colour = c => /^#[0-9a-f]{6}$/i.test(c) ? c : "#a8997f";
const OVERWORLD = "minecraft:overworld";
const SEASONS = ["spring", "summer", "autumn", "winter"];
const MONTHS = ["thaw", "sowing", "blossom", "midsun", "haymonth", "reaping", "leaffall", "hunting", "frostfall", "deepwinter", "wolfmoon", "snowmelt"];
const HOUR = 3600e3;

const data = { state: {}, status: {}, players: [], tribes: [], npc: [], map: {}, history: [], activity: [] };
let lastAnswer = 0; // when the world last gave its numbers

/* ---------- tabs ---------- */
const TABS = ["overview", "players", "tribes", "npc", "map"];
/** The open player's uuid ("#players/<uuid>"), or null. */
const openPlayer = () => (location.hash.match(/^#players\/([0-9a-f-]{36})$/i) || [])[1] || null;
function showTab() {
  const first = location.hash.slice(1).split("/")[0], tab = TABS.includes(first) ? first : "overview";
  for (const t of TABS) $(t).classList.toggle("open", t === tab);
  document.querySelectorAll(".tabs a").forEach(a => a.dataset.tab === tab ? a.setAttribute("aria-current", "page") : a.removeAttribute("aria-current"));
  if (tab === "map") map.resize();
  renderPlayers();
}
window.addEventListener("hashchange", () => {
  showTab();
  if (openPlayer()) { scrollTo(0, 0); loadDetail(); }
});
/** Shows the map at once (hashchange fires later), so the canvas has its size before we centre or fit it. */
function openMap() {
  location.hash = "#map";
  showTab();
}

/* ---------- polling ---------- */
async function get(path) {
  // A hung request must fail (and reach poll's catch/finally), or polling would stop for good.
  const r = await fetch(path, { cache: "no-store", signal: AbortSignal.timeout(5000) });
  if (!r.ok) throw Object.assign(new Error(path + " " + r.status), { status: r.status });
  return r.json();
}
const isUp = () => data.state.state === "online" || data.state.state === "stopping";

async function poll() {
  try {
    data.state = await get("/api/state").catch(() => ({ state: "offline" }));
    if (isUp()) await pollWorld();
    renderState();
  } catch (e) {
    console.warn(e); // stopped between two answers: the next round tells
  } finally {
    setTimeout(poll, isUp() ? 2000 : 1000); // next poll only after this one ends, so a slow server never gets overlapping rounds
  }
}

async function pollWorld() {
  const list = v => Array.isArray(v) ? v : [], object = v => v && typeof v === "object" ? v : {};
  const [status, players, tribes, mapData, npc, history, activity] =
    await Promise.all(["status", "players", "tribes", "map", "npc-tribes", "history", "activity"].map(p => get("/api/" + p)));
  if (data.status.version && status.version && status.version !== data.status.version) return location.reload(); // the server came back as a newer version: so should its page
  data.status = object(status);
  data.players = list(players);
  data.tribes = list(tribes);
  data.map = object(mapData);
  data.npc = list(npc);
  data.history = list(history);
  data.activity = list(activity);
  for (const t of [...data.tribes, ...(data.map.tribes || []), ...data.npc]) t.colour = colour(t.colour);
  lastAnswer = Date.now();
  render();
  loadDetail();
}

function render() {
  renderOverview();
  renderPlayers();
  renderTribes();
  renderNpc();
  map.setData(data.map);
}

/* ---------- what the server is doing ---------- */
const STATES = {
  booting: "Booting", loading_mods: "Loading mods", loading_data: "Loading data", creating_world: "Creating world", loading_world: "Loading world",
  online: "Online", stopping: "Stopping", offline: "Offline",
};
const tpsClass = s => s.tps == null ? "" : s.tps >= s.tpsGoal * .95 ? "good" : s.tps >= s.tpsGoal * .75 ? "warn" : "bad";
const clock = sec => `${Math.floor(sec / 60)}:${String(Math.floor(sec % 60)).padStart(2, "0")}`;

function renderState() {
  const st = data.state.state || "offline", s = data.status, up = isUp(), starting = !up && st !== "offline";
  const silent = data.state.silentSec > 5; // the page answers but the game does not: a long tick
  $("live").className = "live " + (st === "online" && !silent ? "ok" : st === "offline" ? "bad" : "busy");
  $("live-text").textContent = silent ? `Busy for ${clock(data.state.silentSec)}` : STATES[st] || cap(st);
  setHTML($("live-numbers"), st === "online" && !silent && s.tps != null ? `<b>${fmt(s.online)}</b>/${fmt(s.max)} players<i></i><b class="${tpsClass(s)}">${fmt(s.tps, 1)}</b> TPS` : "");
  if (s.name) $("mod-name").textContent = s.name;
  $("mod-version").textContent = s.version ? "v" + s.version : "";
  document.title = (up ? "" : (STATES[st] || st) + " · ") + (s.name || "Jackt") + " server";

  // Starting, or nothing has ever been heard: the start screen. Gone after having been up: the last numbers stay, under a notice.
  const bare = starting || !lastAnswer && !up;
  document.body.classList.toggle("starting", bare);
  document.body.classList.toggle("stale", !bare && st === "offline");
  $("notice").hidden = bare || st === "online";
  if (!$("notice").hidden) $("notice").textContent = st === "stopping" ? "The server is stopping and saving the world."
    : `The server is offline. These are its last numbers, from ${new Date(lastAnswer).toLocaleTimeString("en-GB", { hour: "2-digit", minute: "2-digit" })}. The page picks up again by itself.`;
  if (bare) renderBoot(st);
}

function renderBoot(st) {
  const off = st === "offline";
  const world = st === "creating_world" ? ["creating_world", "Creating world", "A new world is being made, this takes longest"] : ["loading_world", "Loading world", "Opening the saved world"];
  const steps = [["booting", "Booting", "Java and Minecraft start"], ["loading_mods", "Loading mods", "Items, blocks and creatures"],
    ["loading_data", "Loading data", "Recipes, loot and world rules"], world, ["online", "Online", "Open for players"]];
  const at = steps.findIndex(x => x[0] === st);
  $("boot").classList.toggle("off", off);
  $("boot-title").textContent = STATES[st] || cap(st);
  $("boot-detail").textContent = off ? "No answer from the server. This page opens by itself when it starts." : data.state.detail || (steps[at] || [])[2] || "";
  const part = data.state.total > 0 ? data.state.done / data.state.total : null;
  $("boot-bar").hidden = off;
  $("boot-bar").classList.toggle("known", part != null);
  $("boot-bar").firstElementChild.style.width = part == null ? "" : (part * 100).toFixed(0) + "%";
  setHTML($("boot-steps"), off ? "" : steps.map(([, name, what], i) =>
    `<li class="${i < at ? "done" : i === at ? "now" : ""}" ${i === at ? `aria-current="step"` : ""}><b>${name}</b><span>${i < at ? "Done" : i === at ? clock(data.state.forSec || 0) : what}</span></li>`).join(""));
  $("boot-time").textContent = off ? "" : `${clock(data.state.bootSec || 0)} since the server was started`;
}

/* ---------- overview ---------- */
const gb = mb => mb == null ? "—" : (mb / 1024).toFixed(1);
const size = b => b == null || b < 0 ? "Measuring" : b < 1e9 ? fmt(b / 1e6) + " MB" : fmt(b / 1e9, 1) + " GB";
/** "3 d 4 h", "4 h 12 min", "12 min". */
function span(sec) {
  if (sec == null) return "—";
  const d = Math.floor(sec / 86400), h = Math.floor(sec % 86400 / 3600), m = Math.floor(sec % 3600 / 60);
  return d ? `${d} d ${h} h` : h ? `${h} h ${m} min` : `${m} min`;
}
function ago(t) {
  const s = (Date.now() - t) / 1000;
  return s < 60 ? "just now" : s < 3600 ? `${Math.floor(s / 60)} min ago` : s < 86400 ? `${Math.floor(s / 3600)} h ago` : s < 30 * 86400 ? `${Math.floor(s / 86400)} d ago`
    : new Date(t).toLocaleDateString("en-GB", { day: "numeric", month: "short", year: "numeric" });
}
const bar = (pct, cls = "") => `<span class="bar ${cls}"><i style="width:${Math.max(0, Math.min(100, pct || 0)).toFixed(1)}%"></i></span>`;
const dimName = id => ({ "minecraft:overworld": "Overworld", "minecraft:the_nether": "Nether", "minecraft:the_end": "End" })[id] || pretty(id);

/* Faces come from the server, which fetches skins in the background: one that is not there yet shows the initial and is asked for again a few times. */
const faceTry = {};
function faceMissing(img) {
  const id = img.dataset.id, n = faceTry[id] || 0;
  img.remove();
  if (n < 5) setTimeout(() => faceTry[id] = n + 1, 5000 * (n + 1));
}
document.addEventListener("error", e => { if (e.target.matches?.(".face img")) faceMissing(e.target); }, true);
const face = p => `<span class="face" aria-hidden="true"><b>${esc(p.name[0])}</b><img data-id="${esc(p.uuid)}" src="/faces/${esc(p.uuid)}.png?${faceTry[p.uuid] || 0}" alt=""></span>`;

function renderOverview() {
  const s = data.status;
  const mi = MONTHS.indexOf(s.month);
  drawSky(s);
  $("date").textContent = mi >= 0 && s.dayOfMonth ? `${s.dayOfMonth} ${cap(s.month)}, year ${s.year}` : "—";
  $("date-sub").textContent = s.time ? `${s.time}, ${s.season}. ${s.bloodMoon ? "The blood moon is up" : { clear: "Clear sky", rain: "Rain", thunder: "Thunderstorm" }[s.weather] || ""}.` : "";
  setHTML($("sky-facts"), [["World day", fmt(s.day)], ["World age", s.worldAge ? cap(s.worldAge) + " Age" : "—"], ["Up for", span(s.uptimeSec)]]
    .map(([k, v]) => `<div><dt>${k}</dt><dd>${esc(v)}</dd></div>`).join(""));
  drawWheel(mi >= 0 ? mi * 30 + (s.dayOfMonth || 1) - 1 : null, s);

  const pct = (a, b) => b ? a / b * 100 : 0;
  setHTML($("stats"), [
    { label: "Ticks per second", value: fmt(s.tps, 1), cls: tpsClass(s), hint: s.tpsGoal === 10 && !s.online ? "Half speed while empty" : `${fmt(s.tpsGoal, 0)} is full speed`, bar: pct(s.tps, s.tpsGoal) },
    { label: "Time per tick", value: `${fmt(s.mspt, 1)}<small>ms</small>`, cls: s.mspt > 50 ? "bad" : s.mspt > 40 ? "warn" : "", hint: `Slowest lately ${fmt(s.msptMax, 1)}, limit 50`, bar: pct(s.mspt, 50) },
    { label: "Players online", value: `${fmt(s.online)}<small>of ${fmt(s.max)}</small>`, hint: `${fmt(data.players.length)} have played here`, bar: pct(s.online, s.max) },
    { label: "Memory", value: `${gb(s.memUsedMb)}<small>of ${gb(s.memMaxMb)} GB</small>`, hint: `${fmt(pct(s.memUsedMb, s.memMaxMb))}% in use`, bar: pct(s.memUsedMb, s.memMaxMb) },
    { label: "Processor", value: `${fmt(s.cpu)}<small>%</small>`, hint: `Whole machine ${fmt(s.cpuAll)}%`, bar: s.cpu },
    { label: "World on disk", value: s.worldBytes >= 0 ? size(s.worldBytes).replace(/ (\w+)$/, "<small>$1</small>") : "—", hint: s.freeBytes >= 0 ? `${size(s.freeBytes)} free` : "Measuring" },
  ].map(t => `<article class="card stat"><p class="label">${t.label}</p><p class="value ${t.cls || ""}">${t.value}</p>${t.bar == null ? "" : bar(t.bar)}<p class="hint">${t.hint}</p></article>`).join(""));

  for (const c of CHARTS) drawChart(c);

  const online = data.players.filter(p => p.online).sort((a, b) => a.name.localeCompare(b.name));
  setHTML($("online-now"), online.map(p => `<li><a href="#players/${esc(p.uuid)}">${face(p)}<span><b>${esc(p.name)}</b><small>${p.tribe ? esc(p.tribe) : "No tribe"}</small></span><span class="end">${esc(dimName(p.dim))}</span></a></li>`).join("")
    || `<li class="none">Nobody is online right now.</li>`);
  const top = data.players.filter(p => p.totalLevel).sort((a, b) => b.totalLevel - a.totalLevel).slice(0, 5);
  setHTML($("top-players"), top.map((p, i) => `<li><a href="#players/${esc(p.uuid)}"><i class="place">${i + 1}</i>${face(p)}<span><b>${esc(p.name)}</b><small>${span(p.playTicks / 20)} played</small></span><span class="end"><b>${fmt(p.totalLevel)}</b></span></a></li>`).join("")
    || `<li class="none">No players yet.</li>`);

  setHTML($("activity"), data.activity.map(a => `<li class="${esc(a.kind)}"><svg viewBox="0 0 16 16" aria-hidden="true"><path d="${EVENTS[a.kind] || EVENTS.join}"/></svg><a href="#players/${esc(a.uuid)}">${esc(a.text)}</a><time>${ago(a.t)}</time></li>`).join("")
    || `<li class="none">Nothing has happened since the server started.</li>`);

  setHTML($("dims"), (s.dims || []).map(d => `<tr><td>${esc(dimName(d.id))}</td><td class="num">${fmt(d.players)}</td><td class="num">${fmt(d.chunks)}</td><td class="num">${fmt(d.entities)}</td></tr>`).join("")
    + `<tr class="sum"><td>All</td><td class="num">${fmt(s.online)}</td><td class="num">${fmt(s.loadedChunks)}</td><td class="num">${fmt(s.entities)}</td></tr>`);
  setHTML($("creatures"), bars(s.creatures?.map(c => [c.name, c.count]) || []) || `<li class="none">No creatures are loaded.</li>`);

  const yes = v => v ? "On" : "Off";
  setHTML($("details"), [
    ["World", s.world], ["Difficulty", cap(s.difficulty)], ["Game mode", cap(s.gameMode)], ["View distance", `${fmt(s.viewDistance)} chunks`], ["Simulation distance", `${fmt(s.simulationDistance)} chunks`],
    ["Player tribes", fmt(data.tribes.length)], ["NPC tribes", fmt(data.npc.length)], ["Port", s.port], ["Account check", yes(s.onlineMode)], ["Whitelist", yes(s.whitelist)],
    ["Mod", s.version], ["Minecraft", s.minecraft], ["NeoForge", s.neoforge], ["Java", s.java], ["System", s.os], ["Processor cores", fmt(s.cores)], ["Threads", fmt(s.threads)],
  ].map(([k, v]) => `<div><dt>${k}</dt><dd>${esc(v ?? "—")}</dd></div>`).join(""));
}

const EVENTS = {
  join: "M2 8h8M7 5l3 3-3 3M12 2v12", leave: "M14 8H6M9 5L6 8l3 3M2 2v12", death: "M4 13V10.5A5 5 0 1 1 12 10.5V13ZM6 7.5v.1M10 7.5v.1M8 10.5V13",
  advancement: "M8 2l1.8 3.8 4.2.5-3.1 2.9.8 4.1L8 11.3 4.3 13.3l.8-4.1L2 6.3l4.2-.5Z", skill: "M3 13V9M8 13V6M13 13V3",
};

/** A list of names with a bar each, the longest first; every bar against the biggest. */
const bars = pairs => pairs.map(([name, n]) => `<li><span>${esc(name)}</span><b>${fmt(n)}</b>${bar(n / pairs[0][1] * 100)}</li>`).join("");

/* The sky over the camp right now: colours by the world's clock, hills by its season, and its weather. */
const SKY = [[0, "#0b0f1d", "#1b2036"], [4.5, "#141a30", "#3a2f45"], [6.5, "#3f4f74", "#d98a55"], [9, "#4c7796", "#b9c6b4"], [16, "#477090", "#c8bd97"], [18.5, "#3b3f63", "#d9683c"], [20.5, "#151a30", "#4a2f3f"], [24, "#0b0f1d", "#1b2036"]];
const HILLS = { spring: ["#4f6450", "#36492f", "#1f2b1a"], summer: ["#53684a", "#3c5229", "#222f17"], autumn: ["#6b5743", "#6b4325", "#33200f"], winter: ["#8794a0", "#a9b4bc", "#55616b"] };
const mix = (a, b, f) => "#" + [1, 3, 5].map(i => Math.round(parseInt(a.slice(i, i + 2), 16) * (1 - f) + parseInt(b.slice(i, i + 2), 16) * f).toString(16).padStart(2, "0")).join("");
const STARS = Array.from({ length: 70 }, (_, i) => [i * 397 % 1200, i * 211 % 190, i % 5 ? 1 : 1.8]);

function drawSky(s) {
  const [hh, mm] = (s.time || "12:00").split(":").map(Number), hour = hh + mm / 60;
  const i = SKY.findIndex(k => k[0] > hour), a = SKY[i - 1], b = SKY[i], f = (hour - a[0]) / (b[0] - a[0]);
  const grey = s.weather && s.weather !== "clear" ? .45 : 0;
  const top = mix(mix(a[1], b[1], f), "#2b3038", grey), low = mix(mix(a[2], b[2], f), "#4a4f55", grey);
  const day = hour >= 6 && hour < 19, t = day ? (hour - 6) / 13 : ((hour + 24 - 19) % 24) / 11; // the sun's or the moon's way over the sky
  const x = 560 + t * 560, y = 190 - Math.sin(t * Math.PI) * 130, dark = day ? Math.max(0, .35 - Math.sin(t * Math.PI) * .6) : .62;
  const hills = HILLS[s.season] || HILLS.summer, orb = day ? "#ffe2a0" : s.bloodMoon ? "#d8402c" : "#e8ecf4";
  const ridge = (c, d, k) => `<path d="${d}" fill="${mix(mix(c, low, k), "#0b0d14", dark)}"/>`;
  setHTML($("sky"), `<defs><linearGradient id="sky-g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${top}"/><stop offset=".8" stop-color="${low}"/></linearGradient>
    <radialGradient id="orb-g"><stop offset="0" stop-color="${orb}" stop-opacity=".55"/><stop offset="1" stop-color="${orb}" stop-opacity="0"/></radialGradient></defs>
    <rect width="1200" height="340" fill="url(#sky-g)"/>
    ${day || grey ? "" : STARS.map(([sx, sy, r]) => `<circle cx="${sx}" cy="${sy}" r="${r}" fill="#fff" opacity=".7"/>`).join("")}
    <g opacity="${grey ? .35 : 1}"><circle cx="${x.toFixed(0)}" cy="${y.toFixed(0)}" r="90" fill="url(#orb-g)"/><circle cx="${x.toFixed(0)}" cy="${y.toFixed(0)}" r="${day ? 22 : 18}" fill="${orb}"/></g>
    ${ridge(hills[0], "M0 235 L110 190 L210 222 L340 150 L450 205 L560 170 L690 225 L820 160 L930 208 L1050 165 L1200 215 V340 H0Z", .35)}
    ${ridge(hills[1], "M0 262 C150 225 260 280 420 258 C560 238 680 285 830 262 C970 240 1080 270 1200 246 V340 H0Z", .12)}
    ${ridge(hills[2], "M0 305 C220 280 420 312 640 298 C860 284 1020 312 1200 292 V340 H0Z", 0)}
    <g class="camp"><path d="M870 297 L896 250 L922 297Z M930 299 L950 264 L972 299Z" fill="${mix("#8a6a45", "#0b0d14", dark * .8)}"/><path d="M889 297 L896 272 L904 297Z" fill="${mix("#3b2a1c", "#0b0d14", dark * .5)}"/>
      <circle cx="996" cy="290" r="${day ? 26 : 60}" fill="url(#fire-g)"/><path class="fire" d="M996 276c2 5 6 8 6 14a6 6 0 0 1-12 0c0-4 2-5 3-8 1 2 1 2 2 3 0-3 0-6 1-9z" fill="#f0883e"/></g>
    <defs><radialGradient id="fire-g"><stop offset="0" stop-color="#ff9a45" stop-opacity=".6"/><stop offset="1" stop-color="#ff9a45" stop-opacity="0"/></radialGradient></defs>
    ${grey ? `<g class="rain ${s.season === "winter" ? "snow" : ""}">${STARS.map(([sx, sy]) => `<path d="M${sx} ${sy * 1.7 - 20} l-5 16"/>`).join("")}</g>` : ""}`);
}

const SEASON_COLOURS = ["#93b06c", "#d6a44e", "#c26a3c", "#9fb4bd"];
function arc(r, a0, a1, reverse) {
  const p = a => [Math.cos(a) * r, Math.sin(a) * r].map(v => v.toFixed(2)).join(" ");
  return reverse ? `M${p(a1)} A${r} ${r} 0 0 0 ${p(a0)}` : `M${p(a0)} A${r} ${r} 0 0 1 ${p(a1)}`;
}

/** The year as a wheel: four season bands starting at the top with Thaw, month ticks, and the current day marked. */
function drawWheel(doy, s) {
  const ang = d => d / 360 * Math.PI * 2 - Math.PI / 2;
  const cur = doy == null ? -1 : Math.floor(doy / 90);
  let out = `<defs>`;
  for (let i = 0; i < 4; i++) {
    const bottom = i === 1 || i === 2; // text on the lower half runs the other way so it stays upright
    out += `<path id="sp${i}" d="${arc(bottom ? 103 : 97, ang(i * 90 + 2), ang(i * 90 + 88), bottom)}"/>`;
  }
  out += `</defs>`;
  for (let i = 0; i < 4; i++) {
    const op = i === cur ? 1 : .35;
    out += `<path d="${arc(96, ang(i * 90 + .6), ang(i * 90 + 89.4))}" stroke="${SEASON_COLOURS[i]}" stroke-width="22" fill="none" opacity="${op}"/>`;
  }
  for (let m = 0; m < 12; m++) {
    const a = ang(m * 30), c = Math.cos(a), si = Math.sin(a), r0 = m % 3 ? 82 : 78;
    out += `<line x1="${(c * r0).toFixed(1)}" y1="${(si * r0).toFixed(1)}" x2="${(c * 72).toFixed(1)}" y2="${(si * 72).toFixed(1)}" stroke="#a8997f" stroke-width="${m % 3 ? 1 : 1.6}" opacity=".7"/>`;
  }
  for (let i = 0; i < 4; i++)
    out += `<text class="wheel-season" fill-opacity="${i === cur ? 1 : .7}" style="fill:${i === cur ? "#1d1813" : "#ece2cf"}"><textPath href="#sp${i}" startOffset="50%" text-anchor="middle">${cap(SEASONS[i])}</textPath></text>`;
  if (doy != null) {
    // The hand stops inside the ring so it never covers a season name; an ember notch outside marks the same day.
    const deg = doy + .5, a = ang(deg), c = Math.cos(a), si = Math.sin(a);
    out += `<line x1="${(c * 42).toFixed(1)}" y1="${(si * 42).toFixed(1)}" x2="${(c * 70).toFixed(1)}" y2="${(si * 70).toFixed(1)}" stroke="#ece2cf" stroke-width="2.5" stroke-linecap="round"/>`;
    out += `<path d="M0 -107 L-6 -117 L6 -117Z" fill="#e2683c" stroke="#1d1813" stroke-width="1.5" stroke-linejoin="round" transform="rotate(${deg})"/>`;
    out += `<text class="wheel-centre" text-anchor="middle" y="6">${esc(s.dayOfMonth)}</text>`;
    out += `<text class="wheel-centre-sub" text-anchor="middle" y="26">${esc(cap(s.month))}</text>`;
  }
  setHTML($("wheel"), out);
  $("wheel").setAttribute("aria-label", doy == null ? "The year" : `Day ${doy + 1} of 360, ${s.season}`);
}

/* Line charts of the last hour: one measure each, x is time (so a gap stays visible), and a crosshair that reads out the nearest sample. */
const CHARTS = [
  { id: "tps", title: "Ticks per second", col: 1, unit: "", d: 1, top: () => 20, note: v => `Lowest ${fmt(Math.min(...v), 1)}` },
  { id: "mspt", title: "Time per tick", col: 2, unit: " ms", d: 1, top: v => Math.max(50, ...v), note: v => `Highest ${fmt(Math.max(...v), 1)} ms` },
  { id: "pl", title: "Players online", col: 3, unit: "", d: 0, top: v => Math.max(4, ...v), note: v => `Most ${fmt(Math.max(...v))}` },
  { id: "mem", title: "Memory", col: 4, unit: " GB", d: 1, scale: 1 / 1024, top: () => (data.status.memMaxMb || 4096) / 1024, note: v => `Highest ${fmt(Math.max(...v), 1)} GB` },
];
$("charts").innerHTML = CHARTS.map(c => `<article class="card chart" id="chart-${c.id}"><header><h3>${c.title}</h3><span class="note"></span></header>
  <div class="plot"><span class="max"></span><svg viewBox="0 0 300 80" preserveAspectRatio="none" role="img"></svg><i class="cross" hidden></i><span class="tip" hidden></span></div>
  <p class="axis"><span>An hour ago</span><span>Now</span></p></article>`).join("");
for (const c of CHARTS) {
  const plot = $("chart-" + c.id).querySelector(".plot"), cross = plot.querySelector(".cross"), tip = plot.querySelector(".tip");
  plot.addEventListener("pointermove", e => {
    const r = plot.getBoundingClientRect(), t = Date.now() - HOUR + (e.clientX - r.left) / r.width * HOUR;
    const h = data.history.reduce((best, x) => !best || Math.abs(x[0] - t) < Math.abs(best[0] - t) ? x : best, null);
    if (!h) return;
    const at = Math.max(0, Math.min(1, (h[0] - Date.now() + HOUR) / HOUR)) * 100;
    cross.style.left = tip.style.left = at + "%";
    tip.style.transform = `translateX(${-at}%)`;
    tip.textContent = `${new Date(h[0]).toLocaleTimeString("en-GB", { hour: "2-digit", minute: "2-digit" })}  ${fmt(h[c.col] * (c.scale || 1), c.d)}${c.unit}`;
    cross.hidden = tip.hidden = false;
  });
  plot.addEventListener("pointerleave", () => cross.hidden = tip.hidden = true);
}

function drawChart(c) {
  const el = $("chart-" + c.id), now = Date.now(), W = 300, H = 80, values = data.history.map(h => h[c.col] * (c.scale || 1));
  const top = c.top(values), x = t => (W * Math.max(0, t - now + HOUR) / HOUR).toFixed(1), y = v => (H - 1 - (H - 4) * Math.min(1, v / top)).toFixed(1);
  el.querySelector(".note").textContent = values.length ? c.note(values) : "Collecting";
  el.querySelector(".max").textContent = fmt(top, top % 1 ? 1 : 0) + c.unit;
  let out = `<path class="grid" d="M0 ${y(top)}H${W}M0 ${y(top / 2)}H${W}M0 ${H - 1}H${W}"/>`;
  if (values.length) {
    const pts = data.history.map((h, i) => `${x(h[0])} ${y(values[i])}`);
    pts.push(`${W} ${y(values.at(-1))}`);
    out += `<path class="area" d="M${pts[0].split(" ")[0]} ${H - 1}L${pts.join("L")}V${H - 1}Z"/><path class="line" d="M${pts.join("L")}"/>`;
  }
  const svg = el.querySelector("svg");
  setHTML(svg, out);
  svg.setAttribute("aria-label", values.length ? `${c.title} in the last hour, now ${fmt(values.at(-1), c.d)}${c.unit}. ${c.note(values)}` : c.title);
}

/* ---------- players ---------- */
const tribeByName = name => data.tribes.find(t => t.name === name);
const tribeTag = name => name ? `<span class="swatch" style="background:${esc(tribeByName(name)?.colour || "#a8997f")}"></span>${esc(name)}` : `<span class="dim">No tribe</span>`;
const SORTS = {
  online: (a, b) => b.online - a.online || (b.lastSeen || 0) - (a.lastSeen || 0),
  level: (a, b) => (b.totalLevel || 0) - (a.totalLevel || 0),
  time: (a, b) => (b.playTicks || 0) - (a.playTicks || 0),
  name: () => 0,
};
const cards = new Map(); // uuid -> its card: kept between refreshes, so focus stays and faces do not blink

function renderPlayers() {
  const open = openPlayer();
  $("players-list").hidden = !!open;
  $("player").hidden = !open;
  if (open) return renderDetail(open);
  const q = $("player-search").value.trim().toLowerCase(), all = data.players;
  const shown = all.filter(p => !q || (p.name + " " + (p.tribe || "")).toLowerCase().includes(q)).sort((a, b) => SORTS[$("player-sort").value](a, b) || a.name.localeCompare(b.name));
  $("player-count").textContent = all.length ? `${fmt(all.filter(p => p.online).length)} online, ${fmt(all.length)} in all` : "";
  $("players-empty").hidden = shown.length > 0;
  $("players-empty").textContent = all.length ? "No player matches the search." : "Nobody has played here yet.";
  const keep = new Set(shown.map(p => p.uuid));
  for (const [id, el] of cards) if (!keep.has(id)) { el.remove(); cards.delete(id); }
  shown.forEach((p, i) => {
    let el = cards.get(p.uuid);
    if (!el) {
      el = document.createElement("a");
      el.href = "#players/" + p.uuid;
      el.innerHTML = `<div></div><div class="player-body"></div>`;
      cards.set(p.uuid, el);
    }
    el.className = "card player" + (p.online ? " on" : "");
    setHTML(el.firstElementChild, face(p));
    setHTML(el.lastElementChild, `<h3>${esc(p.name)}</h3><p class="tribe-line">${tribeTag(p.tribe)}</p>
      <p class="level"><b>${fmt(p.totalLevel)}</b><span>total level</span></p>
      ${p.online ? `<div class="vitals">${vital("Health", p.health, p.maxHealth || 20, "health")}${vital("Food", p.food, 20, "food")}</div>`
        : `<p class="best">${p.bestSkill ? `Best at ${esc(p.bestSkill)}, level ${fmt(p.bestLevel)}` : "No skill trained yet"}</p>`}
      <dl><div><dt>Played</dt><dd>${span(p.playTicks == null ? null : p.playTicks / 20)}</dd></div><div><dt>Deaths</dt><dd>${fmt(p.deaths)}</dd></div><div><dt>Kills</dt><dd>${fmt(p.kills)}</dd></div></dl>
      <p class="seen">${p.online ? `<span class="pip on"></span>Online in ${esc(dimName(p.dim))}<span class="end">${fmt(p.ping)} ms</span>` : `<span class="pip"></span>${p.lastSeen ? "Seen " + ago(p.lastSeen) : "Offline"}`}</p>`);
    if ($("player-cards").children[i] !== el) $("player-cards").insertBefore(el, $("player-cards").children[i] || null);
  });
}
$("player-search").addEventListener("input", renderPlayers);
$("player-sort").addEventListener("change", renderPlayers);

const vital = (name, v, max, cls) => `<div class="vital"><span>${name}</span><b>${fmt(v, v % 1 ? 1 : 0)}</b>${bar(v / max * 100, cls)}</div>`;

/* One player in full. */
let detail = null, detailMissing = null, asking = null;
const unfolded = new Set(); // stat lists shown whole
async function loadDetail() {
  const id = openPlayer(), card = data.players.find(p => p.uuid === id);
  if (!id || !isUp() || asking === id || detail?.uuid === id && !card?.online && !detail.online) return; // somebody who is away does not change
  asking = id;
  try {
    const d = await get("/api/player/" + id);
    if (openPlayer() !== id) return;
    detail = d;
    detailMissing = null;
  } catch (e) {
    if (e.status === 404) detailMissing = id;
  } finally {
    if (asking === id) asking = null;
  }
  if (openPlayer() === id) renderDetail(id);
}

const SKILL_ICONS = {
  smithing: "iron_smithing_hammer", mining: "steel_pickaxe", farming: "bronze_hoe", fishing: "bone_hook_fishing_rod", slaughter: "iron_knife", woodcutting: "steel_axe", gold_smithing: "gold_ring",
  cooking: "cooked_haunch", hunting: "bronze_spear", masonry: "iron_chisel", leatherworking: "leather_satchel", fletching: "bronze_arrow", magic: "elders_staff", monster_hunting: "troll_tusk_knife",
  trading: "gold_coin_3", husbandry: "bronze_milk_bucket", herblore: "marmot_salve", faith: "spirit_mask", archery: "horn_bow", melee: "steel_sword", defense: "steel_chestplate",
};
const STAT_LISTS = { mined: "Blocks mined", crafted: "Items made", used: "Items used", broken: "Tools worn out", picked_up: "Picked up", dropped: "Dropped", killed: "Creatures killed", killed_by: "Killed by" };
const SLOTS = { hand: "In hand", offhand: "Off hand", head: "Head", chest: "Chest", legs: "Legs", feet: "Feet", cloak: "Cloak", neck: "Neck", back: "Back", ring_1: "Ring", ring_2: "Ring", hip: "Hip", hip_2: "Hip", charm: "Charm" };

/** A general stat as [name, text]: distances are counted in cm, times in ticks and damage in tenths. */
function generalStat([id, n]) {
  const key = id.replace(/^[^:]*:/, "");
  if (key.endsWith("_one_cm")) return [pretty(key.slice(0, -7)) + " distance", n < 1e5 ? fmt(n / 100) + " m" : fmt(n / 1e5, 1) + " km"];
  if (/time/.test(key)) return [pretty(key), span(n / 20)];
  if (key.startsWith("damage_")) return [pretty(key), fmt(n / 10, 1)];
  return [pretty(key), fmt(n)];
}

function renderDetail(id) {
  const el = $("player"), d = detail?.uuid === id ? detail : null;
  if (!d) {
    for (const part of el.querySelectorAll("[data-part]")) setHTML(part, "");
    $("player-wait").hidden = false;
    $("player-wait").textContent = detailMissing === id ? "Nobody with this id has played here." : "Fetching the player";
    return;
  }
  $("player-wait").hidden = true;
  const put = (part, html) => setHTML(el.querySelector(`[data-part="${part}"]`), html);
  const section = (title, note, body) => `<h3>${title}${note ? `<span class="note">${note}</span>` : ""}</h3>${body}`;
  put("face", face(d));
  const t = d.tribe ? tribeByName(d.tribe) : null;
  put("who", `<h2>${esc(d.name)}</h2><p><span class="pip ${d.online ? "on" : ""}"></span>${d.online ? `Online, ${fmt(d.ping)} ms` : d.lastSeen ? `Offline, seen ${ago(d.lastSeen)}` : "Offline"}<i></i>${tribeTag(d.tribe)}${d.rank ? `, ${esc(d.rank)}` : ""}<i></i>${esc(cap(d.gameMode))}</p>`);
  put("numbers", [["Total level", fmt(d.totalLevel)], ["Played", span((d.playTicks || 0) / 20)], ["Kills", fmt(d.kills)], ["Deaths", fmt(d.deaths)]].map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join(""));
  put("vitals", section("Condition", d.online ? "" : "When they left", `<div class="vitals">${vital("Health", d.health, d.maxHealth || 20, "health")}${vital("Food", d.food, 20, "food")}${vital("Sanity", Math.round(d.sanity), 100)}${vital("Warmth", Math.round(d.warmth), 100)}${vital("Faith", Math.round(d.faith), 100)}</div>
    ${d.mana == null ? "" : `<p class="line">Mana<b>${fmt(d.mana)}</b></p>`}
    ${d.dim ? `<p class="line">${d.online ? "Is at" : "Left at"}<b>${fmt(d.x)}, ${fmt(d.y)}, ${fmt(d.z)}</b></p><p class="line">Where<b>${esc(dimName(d.dim))}</b></p>` : ""}
    ${d.dim === OVERWORLD ? `<button type="button" class="button" data-x="${d.x}" data-z="${d.z}">Show on the map</button>` : ""}`));
  const worn = Object.entries(SLOTS).filter(([k]) => d.worn[k]);
  put("worn", section("Wearing", "", worn.length ? worn.map(([k, name]) => `<p class="line">${name}<b>${esc(pretty(d.worn[k]))}</b></p>`).join("") : `<p class="none">Nothing worn or held.</p>`));
  put("skills", section("Skills", `${fmt(d.totalLevel)} levels in all`, `<ul class="skills">${[...d.skills].sort((a, b) => b.level - a.level || b.xp - a.xp).map(s =>
    `<li title="${fmt(s.xp)} XP${s.next ? `, ${fmt(s.next - s.xp)} to level ${s.level + 1}` : ", highest level"}"><img src="/icons/${SKILL_ICONS[s.key] || s.key}.png" alt=""><span>${esc(s.name)}</span><b>${s.level}</b>${bar(s.next ? (s.xp - s.from) / (s.next - s.from) * 100 : 100)}</li>`).join("")}</ul>`));
  const rel = [...d.standings].sort((a, b) => b.value - a.value);
  put("relations", section("Relations", d.tribe ? "Shared by the whole tribe" : "", `${d.bonds.length ? `<p class="bonds">${d.bonds.map(b => `<span>${esc(b)}</span>`).join("")}</p>` : ""}
    ${t && t.members.length > 1 ? `<p class="line">Tribe mates<b>${t.members.filter(m => m.name !== d.name).map(m => esc(m.name)).join(", ")}</b></p>` : ""}
    ${rel.length ? `<ul class="relations">${rel.map(r => `<li><span><span class="swatch" style="background:${colour(r.colour)}"></span>${esc(r.name)}</span><small>${esc(r.standing)}</small><b>${r.value > 0 ? "+" : ""}${fmt(r.value)}</b>
      <span class="swing"><i class="${r.value < 0 ? "neg" : "pos"}" style="width:${Math.min(50, Math.abs(r.value) / 2)}%"></i></span></li>`).join("")}</ul>` : `<p class="none">Has not met any tribe yet.</p>`}`));
  const adv = Object.entries(d.advancements), sum = i => adv.reduce((n, [, v]) => n + v[i], 0);
  put("advancements", section("Advancements", `${fmt(sum(0))} of ${fmt(sum(1))}`, `<ul class="bars">${adv.map(([k, [n, all]]) => `<li><span>${esc(pretty(k))}</span><b>${fmt(n)} / ${fmt(all)}</b>${bar(n / all * 100)}</li>`).join("")}</ul>`));
  put("general", section("General", "", `<dl class="general">${Object.entries(d.stats.custom || {}).map(generalStat).sort((a, b) => a[0].localeCompare(b[0])).map(([k, v]) => `<div><dt>${esc(k)}</dt><dd>${v}</dd></div>`).join("")}</dl>`));
  put("lists", Object.entries(STAT_LISTS).map(([key, title]) => {
    const pairs = Object.entries(d.stats[key] || {}).map(([k, n]) => [pretty(k), n]).sort((a, b) => b[1] - a[1]);
    if (!pairs.length) return "";
    const whole = unfolded.has(key);
    return `<article class="card part">${section(title, fmt(pairs.reduce((n, p) => n + p[1], 0)), `<ul class="bars">${bars(whole ? pairs : pairs.slice(0, 8))}</ul>${pairs.length > 8 ? `<button type="button" class="button" data-list="${key}" aria-expanded="${whole}">${whole ? "Show fewer" : `Show all ${fmt(pairs.length)}`}</button>` : ""}`)}</article>`;
  }).join(""));
}
$("player").addEventListener("click", e => {
  const b = e.target.closest("button");
  if (b?.dataset.list) {
    const key = b.dataset.list;
    if (!unfolded.delete(key)) unfolded.add(key);
    renderDetail(openPlayer());
    $("player").querySelector(`[data-list="${key}"]`)?.focus({ preventScroll: true });
  } else if (b?.dataset.x) {
    openMap();
    map.centre(+b.dataset.x, +b.dataset.z, 4);
  }
});

/* ---------- tribes ---------- */
function renderTribes() {
  const tribes = data.tribes;
  $("tribes-empty").hidden = tribes.length > 0;
  setHTML($("tribe-cards"), tribes.map(t => {
    const online = t.members.filter(m => m.online).length;
    const pit = t.pit ? `${fmt(t.pit.x)}, ${fmt(t.pit.y)}, ${fmt(t.pit.z)}` + (t.pit.dim !== OVERWORLD ? ` <span class="dim-tag">${esc(t.pit.dim)}</span>` : "") : "None yet";
    const rep = Object.entries(t.reputation || {});
    return `<article class="card tribe" style="--tc:${esc(t.colour)}" tabindex="0" role="button" data-id="${esc(t.id)}" aria-label="${esc(t.name)}, show on the map">
      <div class="tribe-head"><span class="banner"></span><div class="tribe-name"><h3>${esc(t.name)}</h3>
        <p>${esc(cap(t.age))} Age, ${t.members.length} ${t.members.length === 1 ? "member" : "members"}${online ? `, ${online} online` : ""}</p></div></div>
      <dl class="facts">
        <div><dt>Fire Pit</dt><dd>${pit}</dd></div>
        <div><dt>Pit size</dt><dd>${t.pit ? (t.big ? "Big" : "Regular") : "—"}</dd></div>
        <div><dt>Territory</dt><dd>${fmt(t.chunks)} ${t.chunks === 1 ? "chunk" : "chunks"}</dd></div>
      </dl>
      <ul class="members">${t.members.map(m => `<li><span class="pip ${m.online ? "on" : ""}" aria-label="${m.online ? "online" : "offline"}"></span>${esc(m.name)}<span class="rank">${esc(cap(m.rank))}</span></li>`).join("")}</ul>
      ${rep.length ? `<p class="rep">Standing with ${rep.map(([k, v]) => `<b>${esc(k)}</b> <span class="${v > 0 ? "pos" : v < 0 ? "neg" : ""}">${v > 0 ? "+" : ""}${fmt(v)}</span>`).join(", ")}</p>` : ""}
      <p class="show">Show on map</p>
    </article>`;
  }).join(""));
}

function goTribe(el) {
  const card = el.closest(".tribe");
  if (!card) return;
  openMap();
  map.fitTribe(card.dataset.id);
}
$("tribe-cards").addEventListener("click", e => goTribe(e.target));
$("tribe-cards").addEventListener("keydown", e => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); goTribe(e.target); } });

/* ---------- NPC tribes ---------- */
const KINDS = { village: "Tribe Village", camp: "Camp" };
const npcText = t => [t.name, KINDS[t.kind], t.temperament, t.specialty, t.age + " age"].join(" ").toLowerCase();

function renderNpc() {
  const q = $("npc-search").value.trim().toLowerCase();
  const all = data.npc;
  const rows = all.filter(t => !q || npcText(t).includes(q)).sort((a, b) => a.name.localeCompare(b.name) || a.x - b.x);
  $("npc-empty").hidden = all.length > 0;
  const focused = document.activeElement?.closest?.("#npc-rows tr")?.dataset.map;
  setHTML($("npc-rows"), rows.length ? rows.map(t => {
    const p = t.people;
    const people = p == null ? `<span class="dim" title="Only counted while the village is loaded">Not loaded</span>`
      : `<b>${fmt(p.total)}</b> <span class="dim">${Object.entries(p.roles).sort().map(([r, n]) => `${n} ${esc(r)}`).join(", ")}</span>`;
    const food = t.food == null ? "" : `, <span class="${t.food < t.foodNeed ? "neg" : "pos"}" title="Growing needs ${fmt(t.foodNeed)} (5 days for everyone)">${fmt(t.food)} food</span>`;
    const stock = t.stock ? `${fmt(t.stock.wood)} wood, ${fmt(t.stock.stone)} stone, ${fmt(t.stock.hides)} hides${food}` : `<span class="dim">—</span>`;
    const score = ([k, v]) => `<span class="nw">${esc(k)} <span class="${v > 0 ? "pos" : v < 0 ? "neg" : ""}">${v > 0 ? "+" : ""}${fmt(v)}</span></span>`;
    const standing = Object.entries(t.standing || {}).map(score).join(", ") || `<span class="dim">No player tribes</span>`;
    const relations = Object.entries(t.relations || {}).sort((x, y) => y[1] - x[1]).map(score).join(", ") || `<span class="dim">—</span>`;
    return `<tr class="go" tabindex="0" data-map="${esc(t.mapId)}" data-x="${t.x}" data-z="${t.z}" title="Show on the map">
      <td><span class="swatch" style="background:${esc(t.colour)}"></span>${esc(t.name)}</td>
      <td>${esc(KINDS[t.kind] || cap(t.kind))}</td>
      <td>${esc(cap(t.temperament))}</td>
      <td>${esc(cap(t.specialty))}</td>
      <td>${esc(cap(t.age))}</td>
      <td class="num">${t.stage == null ? `<span class="dim">—</span>` : fmt(t.stage)}</td>
      <td>${people}</td>
      <td>${stock}</td>
      <td>${fmt(t.x)}, ${fmt(t.y)}, ${fmt(t.z)}</td>
      <td class="standing">${standing}</td>
      <td class="standing" title="Friends from +30">${relations}</td></tr>`;
  }).join("") : all.length ? `<tr><td colspan="11" class="dim">No tribe matches the search.</td></tr>` : "");
  if (focused) [...$("npc-rows").rows].find(r => r.dataset.map === focused)?.focus({ preventScroll: true });
}

function goNpc(el) {
  const tr = el.closest("tr.go");
  if (!tr) return;
  openMap();
  if (!map.fitTribe(tr.dataset.map)) map.centre(+tr.dataset.x, +tr.dataset.z, 2);
}
$("npc-search").addEventListener("input", renderNpc);
$("npc-rows").addEventListener("click", e => goNpc(e.target));
$("npc-rows").addEventListener("keydown", e => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); goNpc(e.target); } });

/* ---------- map ---------- */
const map = (() => {
  const canvas = $("map-canvas"), ctx = canvas.getContext("2d");
  const hit = document.createElement("canvas").getContext("2d"); // identity transform, for point-in-territory tests in block space
  const REGION = 512, MIN = .25, SMALL = 128, MAX = 8, RELOAD = 10e3, RETRY = 30e3, FORGET = 180e3;
  const HALO = "rgba(18, 13, 9, .9)";
  const SPAWN_BLUE = "#9fe8ff"; // the Spawn Spirit's light
  const WARD_VIOLET = "#b48cff"; // Eldrin's ward
  const LINDEN = "#8db65a"; // Lindholt's land
  const ASH_GREY = "#a59d8f"; // Ashford's land
  const MOON_VIOLET = "#c9a8ff"; // a moonwood's leaves
  const SAND = "#e8dcc0"; // every village in one neutral colour, so villages never read as a tribe
  /** The tribe colour mixed toward white: the kept-loaded heart of a territory, lighter than the land round it. */
  const light = (c, f) => "#" + [1, 3, 5].map(i => Math.round(parseInt(c.slice(i, i + 2), 16) * (1 - f) + 255 * f).toString(16).padStart(2, "0")).join("");
  let w = 0, h = 0, dpr = 1;
  let cx = 0, cz = 0, s = 1, target = 1, anchor = null; // centre block, pixels per block, zoom goal, {sx, sy, bx, bz}
  let mapData = {}, paths = new Map(), loadedPaths = new Map(), villagePaths = [], touched = false, dirty = false, mouse = null;
  const tiles = new Map(); // url -> {img, at, missingAt, loading, used}
  let sans = "";
  let drawn = null, extent = null; // "x.z" of every drawn region, and their [x0, z0, x1, z1] in blocks

  async function regions() {
    try {
      const list = await (await fetch("/api/regions")).json();
      if (!list.length) return;
      drawn = new Set(list.map(r => r[0] + "." + r[1]));
      extent = list.reduce((b, [x, z]) => [Math.min(b[0], x * REGION), Math.min(b[1], z * REGION),
        Math.max(b[2], (x + 1) * REGION), Math.max(b[3], (z + 1) * REGION)], [Infinity, Infinity, -Infinity, -Infinity]);
      redraw();
    } catch (e) { /* server away: keep the old list */ }
  }

  function resize() {
    const r = canvas.getBoundingClientRect();
    if (!r.width) return;
    dpr = window.devicePixelRatio || 1;
    w = r.width; h = r.height;
    canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr);
    if (!touched) fitAll();
    redraw();
  }
  window.addEventListener("resize", resize);

  const toScreen = (bx, bz) => [(bx - cx) * s + w / 2, (bz - cz) * s + h / 2];
  const toBlock = (sx, sy) => [(sx - w / 2) / s + cx, (sy - h / 2) / s + cz];
  const redraw = () => { if (!dirty) { dirty = true; requestAnimationFrame(frame); } };

  function path(rings) {
    const p = new Path2D();
    for (const r of rings || []) {
      p.moveTo(r[0], r[1]);
      for (let i = 2; i < r.length; i += 2) p.lineTo(r[i], r[i + 1]);
      p.closePath();
    }
    return p;
  }

  function setData(d) {
    mapData = d || {};
    paths = new Map(); loadedPaths = new Map();
    for (const t of mapData.tribeVillages || []) paths.set(t.id, path(t.rings));
    for (const t of mapData.tribes || []) {
      paths.set(t.id, path(t.rings));
      if ((t.loaded || []).length) loadedPaths.set(t.id, path(t.loaded));
    }
    villagePaths = (mapData.villages || []).map(v => path(v.rings));
    renderLegend();
    if (!touched && w) fitAll();
    redraw();
  }

  function bounds(list) {
    let x0 = Infinity, z0 = Infinity, x1 = -Infinity, z1 = -Infinity;
    for (const t of list) for (const r of t.rings) for (let i = 0; i < r.length; i += 2) {
      x0 = Math.min(x0, r[i]); x1 = Math.max(x1, r[i]); z0 = Math.min(z0, r[i + 1]); z1 = Math.max(z1, r[i + 1]);
    }
    return x0 === Infinity ? null : [x0, z0, x1, z1];
  }

  function fit(b) {
    if (!b || !w) return;
    cx = (b[0] + b[2]) / 2; cz = (b[1] + b[3]) / 2;
    s = target = clamp(Math.min(w / (b[2] - b[0] + 96), h / (b[3] - b[1] + 96)));
    anchor = null;
    redraw();
  }
  /* furthest out: everything drawn fits on screen */
  const minZoom = () => extent && w ? Math.min(MIN, w / (extent[2] - extent[0]), h / (extent[3] - extent[1])) : MIN;
  const clamp = v => Math.max(minZoom(), Math.min(MAX, v));

  function fitAll() {
    const b = bounds(mapData.tribes || []);
    if (b) fit(b);
    else {
      const at = (mapData.players || [])[0] || (mapData.landmarks || [])[0];
      if (at) { cx = at.x; cz = at.z; }
    }
  }

  function fitTribe(id) {
    touched = true;
    resize();
    const t = (mapData.tribes || []).find(t => t.id === id) || (mapData.tribeVillages || []).find(t => t.id === id);
    if (t) { fit(bounds([t])); return true; }
    const pit = (data.tribes.find(t => t.id === id) || {}).pit;
    if (pit) centre(pit.x, pit.z, 2);
  }

  function centre(x, z, zoom) {
    touched = true;
    resize();
    cx = x; cz = z;
    s = target = clamp(Math.max(s, zoom || 1));
    anchor = null;
    redraw();
  }

  /* tiles: one image per region, reloaded at most every 10 s while visible; a 404 is remembered for 30 s */
  function tile(rx, rz) {
    const url = `/tiles/${rx}.${rz}.png`, now = Date.now();
    let t = tiles.get(url);
    if (!t) tiles.set(url, t = { img: null, at: 0, missingAt: 0, loading: false });
    t.used = now;
    const side = s < MIN ? SMALL : REGION; // far out: hundreds of regions, so keep small copies and reload them seldom
    const stale = t.img ? t.img.width < side || now - t.at > (s < MIN ? RELOAD * 12 : RELOAD) : t.missingAt ? now - t.missingAt > RETRY : true;
    if (stale && !t.loading) {
      t.loading = true;
      const img = new Image();
      img.onload = () => {
        let kept = img;
        if (side < REGION) {
          kept = document.createElement("canvas");
          kept.width = kept.height = side;
          kept.getContext("2d").drawImage(img, 0, 0, side, side);
        }
        t.img = kept; t.at = Date.now(); t.missingAt = 0; t.loading = false; redraw(); };
      img.onerror = () => { if (!t.img) t.missingAt = Date.now(); else t.at = Date.now(); t.loading = false; };
      img.src = url + "?v=" + now; // path is what the server matches; the query only defeats the browser's image cache
    }
    return t.img;
  }

  function frame() {
    dirty = false;
    if (!$("map").classList.contains("open")) return; // hidden tab: no drawing, no tile fetches (showTab redraws on open)
    // Smooth zoom: ease toward the goal in log space, keeping the block under the cursor still.
    if (Math.abs(Math.log(target / s)) > .002) {
      s = Math.exp(Math.log(s) + (Math.log(target) - Math.log(s)) * .28);
      redraw();
    } else s = target;
    if (anchor) { cx = anchor.bx - (anchor.sx - w / 2) / s; cz = anchor.bz - (anchor.sy - h / 2) / s; }
    draw();
  }

  function draw() {
    if (!w) return; // hidden tab: nothing to size against yet
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.fillStyle = "#15110d";
    ctx.fillRect(0, 0, w, h);
    const [bx0, bz0] = toBlock(0, 0), [bx1, bz1] = toBlock(w, h);

    ctx.imageSmoothingEnabled = s < 1; // crisp block pixels when zoomed in, smooth when shrunk
    for (let rx = Math.floor(bx0 / REGION); rx <= Math.floor(bx1 / REGION); rx++)
      for (let rz = Math.floor(bz0 / REGION); rz <= Math.floor(bz1 / REGION); rz++) {
        if (drawn && !drawn.has(rx + "." + rz)) continue;
        const img = tile(rx, rz);
        if (!img) continue;
        const [x0, y0] = toScreen(rx * REGION, rz * REGION), [x1, y1] = toScreen((rx + 1) * REGION, (rz + 1) * REGION);
        const X0 = Math.round(x0), Y0 = Math.round(y0); // whole pixels so neighbouring tiles meet without seams
        ctx.drawImage(img, X0, Y0, Math.round(x1) - X0, Math.round(y1) - Y0);
      }

    const now = Date.now();
    for (const [url, t] of tiles) if (now - t.used > FORGET && !t.loading) tiles.delete(url); // regions not in view for 3 min, 404s too

    grid(bx0, bz0, bx1, bz1);
    spawnGround();
    capitalGround();
    villages();
    territories();
    landmarks();
    fires();
    players();
    labels();
    $("zoom-level").textContent = (s >= 1 ? s.toFixed(s % 1 ? 1 : 0) : s.toFixed(s < .1 ? 3 : 2)) + "×";
    readout();
  }

  function grid(bx0, bz0, bx1, bz1) {
    const step = s >= 3 ? 16 : REGION;
    ctx.beginPath();
    for (let x = Math.ceil(bx0 / step) * step; x <= bx1; x += step) { const X = Math.round(toScreen(x, 0)[0]) + .5; ctx.moveTo(X, 0); ctx.lineTo(X, h); }
    for (let z = Math.ceil(bz0 / step) * step; z <= bz1; z += step) { const Y = Math.round(toScreen(0, z)[1]) + .5; ctx.moveTo(0, Y); ctx.lineTo(w, Y); }
    ctx.strokeStyle = step === 16 ? "rgba(0, 0, 0, .13)" : "rgba(236, 226, 207, .05)";
    ctx.lineWidth = 1;
    ctx.stroke();
  }

  const blockSpace = () => ctx.setTransform(dpr * s, 0, 0, dpr * s, dpr * (w / 2 - cx * s), dpr * (h / 2 - cz * s));

  /* Each tribe: a light fill, then its edge drawn only inside its own land (clipped), so two tribes sharing a border
     each keep their full colour band with a dark seam between, however alike the colours are. */
  /** NPC villages first, so a player tribe is drawn on top where they meet. */
  const lands = () => [...(mapData.tribeVillages || []), ...(mapData.tribes || [])];

  function territories() {
    for (const t of lands()) {
      const p = paths.get(t.id);
      ctx.save();
      blockSpace();
      ctx.globalAlpha = .25;
      ctx.fillStyle = t.colour;
      ctx.fill(p, "evenodd");
      ctx.globalAlpha = 1;
      ctx.clip(p, "evenodd");
      ctx.lineJoin = "miter";
      ctx.strokeStyle = HALO; ctx.lineWidth = 12 / s; ctx.stroke(p); // half of each width shows inside: 3.5 px colour, 2.5 px dark seam
      ctx.strokeStyle = t.colour; ctx.lineWidth = 7 / s; ctx.stroke(p);
      ctx.restore();
      const lp = loadedPaths.get(t.id);
      if (lp) { // kept loaded: a paler wash and a thin dashed line just inside its edge (clipped, so only the inner half shows)
        ctx.save();
        blockSpace();
        ctx.fillStyle = light(t.colour, .55); ctx.globalAlpha = .3; ctx.fill(lp);
        ctx.globalAlpha = 1;
        ctx.clip(lp);
        ctx.setLineDash([6 / s, 4 / s]);
        ctx.strokeStyle = light(t.colour, .7); ctx.lineWidth = 3 / s; ctx.stroke(lp);
        ctx.restore();
      }
      ctx.save();
      blockSpace();
      ctx.strokeStyle = HALO; ctx.lineWidth = 1.5 / s; ctx.stroke(p); // outer hairline so pale colours hold against snow or sand
      ctx.restore();
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  /* Villages under the tribes: a faint sand wash, a dark halo and a dashed sand edge, the same for every village. */
  function villages() {
    ctx.save();
    blockSpace();
    for (const p of villagePaths) {
      ctx.globalAlpha = .14; ctx.fillStyle = SAND; ctx.fill(p, "evenodd");
      ctx.globalAlpha = 1; ctx.lineJoin = "miter";
      ctx.setLineDash([]); ctx.strokeStyle = HALO; ctx.lineWidth = 4.5 / s; ctx.stroke(p);
      ctx.setLineDash([7 / s, 5 / s]); ctx.strokeStyle = SAND; ctx.lineWidth = 2 / s; ctx.stroke(p);
    }
    ctx.restore();
  }

  /* World Spawn ground and Eldrin's ward (the 3 x 3 chunks round the middle chunk) and Lindholt's land (5 x 5 round its fire): a light wash with a bright edge just inside. */
  const GROUNDS = { world_spawn: [SPAWN_BLUE, 1], eldrin: [WARD_VIOLET, 1], lindholt: [LINDEN, 2], ashford: [ASH_GREY, 5] };
  function spawnGround() {
    ctx.save();
    blockSpace();
    for (const l of (mapData.landmarks || []).filter(m => GROUNDS[m.kind])) {
      const [colour, r] = GROUNDS[l.kind];
      const x = ((l.x >> 4) - r) * 16, z = ((l.z >> 4) - r) * 16, p = new Path2D();
      p.rect(x, z, (2 * r + 1) * 16, (2 * r + 1) * 16);
      ctx.globalAlpha = .22; ctx.fillStyle = colour; ctx.fill(p);
      ctx.globalAlpha = 1; ctx.save(); ctx.clip(p);
      ctx.strokeStyle = HALO; ctx.lineWidth = 8 / s; ctx.stroke(p);
      ctx.strokeStyle = colour; ctx.lineWidth = 4 / s; ctx.stroke(p);
      ctx.restore();
    }
    // a moonwood: a round violet glade of 12 blocks round its foot
    for (const l of (mapData.landmarks || []).filter(m => m.kind === "moonwood")) {
      const p = new Path2D();
      p.arc(l.x + .5, l.z + .5, 12, 0, Math.PI * 2);
      ctx.globalAlpha = .25; ctx.fillStyle = MOON_VIOLET; ctx.fill(p);
      ctx.globalAlpha = 1; ctx.strokeStyle = HALO; ctx.lineWidth = 4 / s; ctx.stroke(p);
      ctx.strokeStyle = MOON_VIOLET; ctx.lineWidth = 2 / s; ctx.stroke(p);
    }
    ctx.restore();
  }

  /* The Capital inside its wall line (its mark's "wall": x, z, ...): a see-through blue wash under a gold edge, its emblem's colours. */
  function capitalGround() {
    ctx.save();
    blockSpace();
    for (const l of (mapData.landmarks || []).filter(m => m.wall)) {
      const p = new Path2D();
      for (let i = 0; i < l.wall.length; i += 2) p.lineTo(l.wall[i] + .5, l.wall[i + 1] + .5);
      p.closePath();
      ctx.globalAlpha = .25; ctx.fillStyle = "#2e4494"; ctx.fill(p);
      ctx.globalAlpha = 1; ctx.lineJoin = "round";
      ctx.strokeStyle = HALO; ctx.lineWidth = 5 / s; ctx.stroke(p);
      ctx.strokeStyle = "#e8be4a"; ctx.lineWidth = 2.5 / s; ctx.stroke(p);
    }
    ctx.restore();
  }

  /* Landmarks: the world spawn's ruin (Highwatch, a broken round tower), an old oak, a waystone with its glowing rune, a tribe's hide tent. Each is drawn in a 24x24 box round its spot. */
  const MARKS = {
    world_spawn: { name: "Highwatch", plural: "Highwatch", parts: [
      ["M-11 12 L-11 10 L11 10 L11 12 Z", "#a9a294"],
      ["M-7 10 L-7 -7 L-6 -10 L-4.5 -9 L-3.5 -12 L-2 -9.5 L-0.5 -8 L1 -5 L2.5 -5.5 L4 -2.5 L5.5 -3 L7 0 L7 10 Z", "#d6cfbf"],
      ["M3 10 L3 -4.2 L4 -2.5 L5.5 -3 L7 0 L7 10 Z", "#b3ab9c"],
      ["M-7 3 L7 3 L7 4 L-7 4 Z", "#8f887a"],
      ["M-2 10 L-2 7 C-2 4.8 2 4.8 2 7 L2 10 Z", "#3b2a1c"],
      ["M8 10 L8 8 L10.5 8 L10.5 10 Z M9.5 8 L9.5 6.3 L11.5 6.3 L11.5 8 Z", "#8f887a"],
      ["M-1.4 0.5 C-1.4 -1.4 1.4 -1.4 1.4 0.5 C1.4 2.4 -1.4 2.4 -1.4 0.5 Z", "#9fe8ff"]] },
    eldrin: { name: "Eldrin's House", plural: "Eldrin's House", parts: [
      ["M-10 12 L-10 3 L3 3 L3 12 Z", "#e6dcc4"],
      ["M-11.5 3.5 L-3.5 -5 L3 2 L3 3.5 Z", "#8a5636"],
      ["M3 12 L3 -4 L10 -4 L10 12 Z", "#a59d8f"],
      ["M1.5 -4 L6.5 -13 L11.5 -4 Z", "#8a5fd6"],
      ["M-5.5 12 L-5.5 7.5 C-5.5 5 -1.5 5 -1.5 7.5 L-1.5 12 Z", "#3b2a1c"],
      ["M5.3 -1 L7.7 -1 L7.7 2.5 L5.3 2.5 Z", "#ffd978"]] },
    ashford: { name: "Ashford", plural: "Ashford", parts: [
      ["M-10 12 L-10 1 L-6 -3 L-2 1 L-2 4 L8 4 L8 12 Z", "#a59d8f"],
      ["M-2 4 L0 2.5 L2 4.5 L4 3 L6 4.5 L8 3.5 L8 4 Z", "#8f887a"],
      ["M4 4 L4 -5 L7 -5 L7 4 Z", "#8f887a"],
      ["M-7 12 L-7 7 L-5 7 L-5 12 Z M1 8 L3 8 L3 10 L1 10 Z", "#2a2420"],
      ["M-10 1 L-6 -3 L-5 -2 L-9 2 Z", "#3a3330"],
      ["M5.5 -5 C4 -8 7 -9 5.5 -12 C8 -10 8 -7.5 6.8 -5 Z", "#c8c2b8"]] },
    lindholt: { name: "Lindholt", plural: "Lindholt", parts: [
      ["M-10 12 L-10 4 L10 4 L10 12 Z", "#7a5434"],
      ["M-10 6.5 L10 6.5 L10 7.5 L-10 7.5 Z M-10 9.5 L10 9.5 L10 10.5 L-10 10.5 Z", "#56381f"],
      ["M-2 12 L-2 6.5 L2 6.5 L2 12 Z", "#c9a676"],
      ["M-12.5 5 L-6 -3 L6 -3 L12.5 5 Z", "#6f9a3e"],
      ["M-12.5 5 L-6 -3 L-4.5 -3 L-10.5 5 Z", "#8db65a"],
      ["M-1 -3 C-2.5 -6 0.5 -7 -0.5 -10 C1.5 -8 1.8 -5.5 1 -3 Z", "#c8c2b8"]] },
    capital_castle: { name: "Royal Castle", plural: "Royal Castle", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-7 7 L-7 -2.6 L-5.6 -2.6 L-5.6 -1.2 L-4.2 -1.2 L-4.2 -2.6 L-2.8 -2.6 L-2.8 0.4 L-2.2 0.4 L-2.2 -5.6 L-0.9 -5.6 L-0.9 -4.4 L0.9 -4.4 L0.9 -5.6 L2.2 -5.6 L2.2 0.4 L2.8 0.4 L2.8 -2.6 L4.2 -2.6 L4.2 -1.2 L5.6 -1.2 L5.6 -2.6 L7 -2.6 L7 7 Z", "#f6ecd0"],
      ["M-0.35 -4.4 L-0.35 -9.2 L3.4 -8 L0.35 -6.9 L0.35 -4.4 Z", "#fae080"],
      ["M-1.6 7 L-1.6 4 C-1.6 2.2 1.6 2.2 1.6 4 L1.6 7 Z", "#0e0c16"],
      ["M-5.4 2 L-4.4 2 L-4.4 4 L-5.4 4 Z M4.4 2 L5.4 2 L5.4 4 L4.4 4 Z M-0.5 -2.4 L0.5 -2.4 L0.5 -0.4 L-0.5 -0.4 Z", "#2e4494"]] },
    capital_market: { name: "Great Market", plural: "Great Market", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-6.6 -1.2 L-5.6 -1.2 L-5.6 7 L-6.6 7 Z M5.6 -1.2 L6.6 -1.2 L6.6 7 L5.6 7 Z", "#d6cfbf"],
      ["M-5.6 2.6 L5.6 2.6 L5.6 7 L-5.6 7 Z", "#c4922c"],
      ["M-4 2.6 C-4 0.4 -1.2 0.4 -1.2 2.6 Z M-0.6 2.6 C-0.6 0.8 1.8 0.8 1.8 2.6 Z M2.2 2.6 C2.2 1 4.4 1 4.4 2.6 Z", "#fae080"],
      ["M-8 -1 L-6.2 -6.4 L6.2 -6.4 L8 -1 Z", "#f6ecd0"],
      ["M-3.72 -6.4 L-1.24 -6.4 L-1.6 -1 L-4.8 -1 Z M1.24 -6.4 L3.72 -6.4 L4.8 -1 L1.6 -1 Z M-6.2 -6.4 L-8 -1 L-8 -1 Z", "#d8563c"],
      ["M-8 -1 C-8 1 -4.8 1 -4.8 -1 Z M-1.6 -1 C-1.6 1 1.6 1 1.6 -1 Z M4.8 -1 C4.8 1 8 1 8 -1 Z", "#f6ecd0"],
      ["M-4.8 -1 C-4.8 1 -1.6 1 -1.6 -1 Z M1.6 -1 C1.6 1 4.8 1 4.8 -1 Z", "#d8563c"]] },
    capital_melee_guild: { name: "Melee Guild", plural: "Melee Guild", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M5 -7.4 L7.4 -7.4 L7.4 -5 L-2 4.4 L-4.4 2 Z", "#f6ecd0"],
      ["M-5 -7.4 L-7.4 -7.4 L-7.4 -5 L2 4.4 L4.4 2 Z", "#d6cfbf"],
      ["M-5.8 1.6 L-1.6 5.8 L-2.8 7 L-7 2.8 Z M5.8 1.6 L1.6 5.8 L2.8 7 L7 2.8 Z", "#fae080"],
      ["M-5 4 L-4 5 L-6.6 7.6 L-7.6 6.6 Z M5 4 L4 5 L6.6 7.6 L7.6 6.6 Z", "#c4922c"]] },
    capital_archery_guild: { name: "Archery Guild", plural: "Archery Guild", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-3.2 -8 C5.6 -4.8 5.6 4.8 -3.2 8 L-3.9 6.7 C2.9 4 2.9 -4 -3.9 -6.7 Z", "#c4922c"],
      ["M-3.75 -7.2 L-3.15 -7.2 L-3.15 7.2 L-3.75 7.2 Z", "#f6ecd0"],
      ["M-6.6 -0.45 L5 -0.45 L5 0.45 L-6.6 0.45 Z", "#fae080"],
      ["M4.4 -2 L8.4 0 L4.4 2 Z M-8 -1.7 L-5.8 -1.7 L-4.8 0 L-5.8 1.7 L-8 1.7 L-7 0 Z", "#f6ecd0"]] },
    capital_magic_guild: { name: "Magic Guild", plural: "Magic Guild", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M0 -8.2 L1.7 -1.7 L8.2 0 L1.7 1.7 L0 8.2 L-1.7 1.7 L-8.2 0 L-1.7 -1.7 Z", "#d9c2ff"],
      ["M0 -4.4 L0.9 -0.9 L4.4 0 L0.9 0.9 L0 4.4 L-0.9 0.9 L-4.4 0 L-0.9 -0.9 Z", "#ffffff"],
      ["M5 -6.6 L5.6 -5.1 L7.1 -4.5 L5.6 -3.9 L5 -2.4 L4.4 -3.9 L2.9 -4.5 L4.4 -5.1 Z M-5 2.8 L-4.5 4.1 L-3.2 4.6 L-4.5 5.1 L-5 6.4 L-5.5 5.1 L-6.8 4.6 L-5.5 4.1 Z", "#fae080"]] },
    capital_harbour: { name: "Harbour", plural: "Harbour", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-7.2 1.4 L-5.3 0.9 C-4.7 4 -2 5.6 0 5.8 C2 5.6 4.7 4 5.3 0.9 L7.2 1.4 C6.5 5.5 3 8.2 0 8.4 C-3 8.2 -6.5 5.5 -7.2 1.4 Z", "#f6ecd0"],
      ["M-8.4 3 L-6.7 -0.8 L-4.2 2.2 Z M8.4 3 L6.7 -0.8 L4.2 2.2 Z", "#f6ecd0"],
      ["M-0.85 -5 L0.85 -5 L0.85 7 L-0.85 7 Z M-4.2 -3.6 L4.2 -3.6 L4.2 -2.1 L-4.2 -2.1 Z", "#f6ecd0"],
      ["M-2.1 -6.6 C-2.1 -7.76 -1.16 -8.7 0 -8.7 C1.16 -8.7 2.1 -7.76 2.1 -6.6 C2.1 -5.44 1.16 -4.5 0 -4.5 C-1.16 -4.5 -2.1 -5.44 -2.1 -6.6 Z", "#fae080"],
      ["M-0.9 -6.6 C-0.9 -7.1 -0.5 -7.5 0 -7.5 C0.5 -7.5 0.9 -7.1 0.9 -6.6 C0.9 -6.1 0.5 -5.7 0 -5.7 C-0.5 -5.7 -0.9 -6.1 -0.9 -6.6 Z", "#2e4494"]] },
    capital_cathedral: { name: "Cathedral", plural: "Cathedral", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-7.2 7 L-7.2 2.2 L-2.3 -0.6 L-2.3 7 Z M2.3 7 L2.3 -0.6 L7.2 2.2 L7.2 7 Z", "#d6cfbf"],
      ["M-2.3 7 L-2.3 -2.2 L0 -6.2 L2.3 -2.2 L2.3 7 Z", "#f6ecd0"],
      ["M-0.45 -9.4 L0.45 -9.4 L0.45 -8.4 L1.5 -8.4 L1.5 -7.5 L0.45 -7.5 L0.45 -6 L-0.45 -6 L-0.45 -7.5 L-1.5 -7.5 L-1.5 -8.4 L-0.45 -8.4 Z", "#fae080"],
      ["M-1.1 0 C-1.1 -0.61 -0.61 -1.1 0 -1.1 C0.61 -1.1 1.1 -0.61 1.1 0 C1.1 0.61 0.61 1.1 0 1.1 C-0.61 1.1 -1.1 0.61 -1.1 0 Z", "#fae080"],
      ["M-1.1 7 L-1.1 4.4 C-1.1 3 1.1 3 1.1 4.4 L1.1 7 Z", "#0e0c16"],
      ["M-5.6 3.6 L-4.4 3.6 L-4.4 5.6 L-5.6 5.6 Z M4.4 3.6 L5.6 3.6 L5.6 5.6 L4.4 5.6 Z", "#2e4494"]] },
    capital_library: { name: "Library", plural: "Library", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-8 -3.4 L8 -3.4 L8 6.6 L0 7.6 L-8 6.6 Z", "#8a6238"],
      ["M-7.4 -4.2 C-5 -5.6 -2 -5.2 0 -3.8 L0 6 C-2 4.6 -5 4.2 -7.4 5.6 Z", "#f6ecd0"],
      ["M7.4 -4.2 C5 -5.6 2 -5.2 0 -3.8 L0 6 C2 4.6 5 4.2 7.4 5.6 Z", "#e4d8b8"],
      ["M-6 -2.2 L-1.5 -1.6 L-1.5 -0.9 L-6 -1.5 Z M-6 0.4 L-1.5 1 L-1.5 1.7 L-6 1.1 Z M-6 3 L-1.5 3.6 L-1.5 4.3 L-6 3.7 Z M6 -2.2 L1.5 -1.6 L1.5 -0.9 L6 -1.5 Z M6 0.4 L1.5 1 L1.5 1.7 L6 1.1 Z", "#8a6238"],
      ["M2.6 2.2 L4 2.4 L4 8.2 L3.3 7.4 L2.6 8 Z", "#d8563c"]] },
    capital_arena: { name: "Arena", plural: "Arena", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-8.4 1.6 C-8.4 -1.49 -4.64 -4 0 -4 C4.64 -4 8.4 -1.49 8.4 1.6 C8.4 4.69 4.64 7.2 0 7.2 C-4.64 7.2 -8.4 4.69 -8.4 1.6 Z", "#d6cfbf"],
      ["M-8.4 0.6 C-8.4 -2.27 -4.64 -4.6 0 -4.6 C4.64 -4.6 8.4 -2.27 8.4 0.6 C8.4 3.47 4.64 5.8 0 5.8 C-4.64 5.8 -8.4 3.47 -8.4 0.6 Z", "#f6ecd0"],
      ["M-5.6 0.8 C-5.6 -0.86 -3.09 -2.2 0 -2.2 C3.09 -2.2 5.6 -0.86 5.6 0.8 C5.6 2.46 3.09 3.8 0 3.8 C-3.09 3.8 -5.6 2.46 -5.6 0.8 Z", "#c4922c"],
      ["M-4.4 1.2 C-4.4 0.04 -2.43 -0.9 0 -0.9 C2.43 -0.9 4.4 0.04 4.4 1.2 C4.4 2.36 2.43 3.3 0 3.3 C-2.43 3.3 -4.4 2.36 -4.4 1.2 Z", "#fae080"],
      ["M-6.6 3.6 L-5.6 4.4 L-5.6 6 L-6.6 5.2 Z M-3.6 5.3 L-2.5 5.6 L-2.5 7 L-3.6 6.7 Z M-0.55 5.8 L0.55 5.8 L0.55 7.2 L-0.55 7.2 Z M3.6 5.3 L2.5 5.6 L2.5 7 L3.6 6.7 Z M6.6 3.6 L5.6 4.4 L5.6 6 L6.6 5.2 Z", "#2e4494"],
      ["M-4.4 -3.6 L-4.4 -8.6 L-1.2 -7.5 L-3.8 -6.5 L-3.8 -3.9 Z M3.8 -3.9 L3.8 -8.6 L7 -7.5 L4.4 -6.5 L4.4 -3.6 Z", "#fae080"]] },
    capital_bank: { name: "Bank", plural: "Bank", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-7 4.6 L1 4.6 L1 6 C1 8.4 -7 8.4 -7 6 Z", "#c4922c"],
      ["M-7 4.6 C-7 3.55 -5.21 2.7 -3 2.7 C-0.79 2.7 1 3.55 1 4.6 C1 5.65 -0.79 6.5 -3 6.5 C-5.21 6.5 -7 5.65 -7 4.6 Z", "#fae080"],
      ["M-6.4 1.2 L1.6 1.2 L1.6 2.6 C1.6 5 -6.4 5 -6.4 2.6 Z", "#c4922c"],
      ["M-6.4 1.2 C-6.4 0.15 -4.61 -0.7 -2.4 -0.7 C-0.19 -0.7 1.6 0.15 1.6 1.2 C1.6 2.25 -0.19 3.1 -2.4 3.1 C-4.61 3.1 -6.4 2.25 -6.4 1.2 Z", "#fae080"],
      ["M-7 -2.2 L1 -2.2 L1 -0.8 C1 1.6 -7 1.6 -7 -0.8 Z", "#c4922c"],
      ["M-7 -2.2 C-7 -3.25 -5.21 -4.1 -3 -4.1 C-0.79 -4.1 1 -3.25 1 -2.2 C1 -1.15 -0.79 -0.3 -3 -0.3 C-5.21 -0.3 -7 -1.15 -7 -2.2 Z", "#fae080"],
      ["M-5.2 -2.2 C-5.2 -2.7 -4.22 -3.1 -3 -3.1 C-1.78 -3.1 -0.8 -2.7 -0.8 -2.2 C-0.8 -1.7 -1.78 -1.3 -3 -1.3 C-4.22 -1.3 -5.2 -1.7 -5.2 -2.2 Z", "#c4922c"],
      ["M0.8 -3.6 C0.8 -5.59 2.41 -7.2 4.4 -7.2 C6.39 -7.2 8 -5.59 8 -3.6 C8 -1.61 6.39 0 4.4 0 C2.41 0 0.8 -1.61 0.8 -3.6 Z", "#c4922c"],
      ["M1.5 -3.6 C1.5 -5.2 2.8 -6.5 4.4 -6.5 C6 -6.5 7.3 -5.2 7.3 -3.6 C7.3 -2 6 -0.7 4.4 -0.7 C2.8 -0.7 1.5 -2 1.5 -3.6 Z", "#fae080"],
      ["M3.3 -4.4 L3.9 -5.6 L4.4 -4.6 L4.9 -5.6 L5.5 -4.4 L5.5 -2.2 L3.3 -2.2 Z", "#c4922c"]] },
    capital_craft: { name: "Crafters' Streets", plural: "Crafters' Streets", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M-7.4 0.4 L4.6 0.4 L4.6 -0.6 L8.2 -0.6 L8.2 1.4 L5.4 3 L3 3 L2 5.2 L4.2 6.2 L4.2 7.8 L-5.2 7.8 L-5.2 6.2 L-3 5.2 L-4 3 L-7.4 3 Z", "#f6ecd0"],
      ["M-2.9 -6.6 L-2.1 -7.6 L5.6 -2 L4.8 -1 Z", "#c4922c"],
      ["M-6.4 -6.4 L-2.8 -9.2 L-0.4 -6 L-4 -3.2 Z", "#d6cfbf"]] },
    capital_inn: { name: "Inn", plural: "Inn", parts: [
      ["M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "#e8be4a"],
      ["M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "#2e4494"],
      ["M3 -1 L5.2 -1 C8 -1 8 5.2 5.2 5.2 L3 5.2 L3 3.7 L4.8 3.7 C6.1 3.7 6.1 0.5 4.8 0.5 L3 0.5 Z", "#f6ecd0"],
      ["M-5.2 -3 L3.2 -3 L3.2 7.4 L-5.2 7.4 Z", "#c4922c"],
      ["M-5.2 0 L3.2 0 L3.2 1 L-5.2 1 Z M-5.2 4.6 L3.2 4.6 L3.2 5.6 L-5.2 5.6 Z", "#8a6238"],
      ["M-6.2 -2.4 C-7 -5.6 -3.6 -6.8 -2.8 -5 C-2 -7.8 2 -7.4 1.8 -5 C4 -6.2 5.2 -3.4 3.9 -2.4 L3.2 -2.4 L3.2 -1.2 L-3 -1.2 C-3 0.6 -5.2 0.6 -5.2 -1.2 L-5.2 -2.4 Z", "#f6ecd0"]] },
    capital: { name: "Kingsreach", plural: "Kingsreach", parts: [
      ["M-10.5 -11.5 L10.5 -11.5 L10.5 1 C10.5 6.5 5.5 10.5 0 12.5 C-5.5 10.5 -10.5 6.5 -10.5 1 Z", "#e8be4a"],
      ["M-8 -9 L8 -9 L8 1 C8 5 4.2 8 0 9.8 C-4.2 8 -8 5 -8 1 Z", "#2e4494"],
      ["M-4.6 -3.6 L-4.6 -7.6 L-2.3 -5.4 L0 -8.4 L2.3 -5.4 L4.6 -7.6 L4.6 -3.6 Z", "#fae080"],
      ["M-4.4 -2.4 L-2.6 -2.4 L-2.6 -1.4 L-0.9 -1.4 L-0.9 -2.4 L0.9 -2.4 L0.9 -1.4 L2.6 -1.4 L2.6 -2.4 L4.4 -2.4 L4.4 0.4 L3 0.4 L3 8.6 L-3 8.6 L-3 0.4 L-4.4 0.4 Z", "#c4922c"],
      ["M-1.4 8.6 L-1.4 5.6 C-1.4 4.2 1.4 4.2 1.4 5.6 L1.4 8.6 Z", "#0e0c16"]] },
    ...Object.fromEntries(["South", "East", "West", "North"].map(side => ["capital_" + side.toLowerCase() + "_gate", { name: `Capital ${side} Gate`, plural: `Capital ${side} Gate`, parts: [
      ["M-11 12 L-11 -8 L-6 -8 L-6 -4 L6 -4 L6 -8 L11 -8 L11 12 Z", "#e8be4a"],
      ["M-9.5 10.5 L-9.5 -6.5 L-7.5 -6.5 L-7.5 -2.5 L7.5 -2.5 L7.5 -6.5 L9.5 -6.5 L9.5 10.5 Z", "#2e4494"],
      ["M-11 -8 L-11 -11 L-9.5 -11 L-9.5 -9.5 L-7.5 -9.5 L-7.5 -11 L-6 -11 L-6 -8 Z M6 -8 L6 -11 L7.5 -11 L7.5 -9.5 L9.5 -9.5 L9.5 -11 L11 -11 L11 -8 Z", "#fae080"],
      ["M-4 10.5 L-4 3 C-4 -1.5 4 -1.5 4 3 L4 10.5 Z", "#0e0c16"],
      ["M-2.2 10.5 L-2.2 1.2 L-1.4 0.9 L-1.4 10.5 Z M1.4 10.5 L1.4 0.9 L2.2 1.2 L2.2 10.5 Z M-4 5.5 L4 5.5 L4 6.3 L-4 6.3 Z", "#c4922c"]] }])),
    ancient_oak: { name: "Ancient Oak", plural: "Ancient Oaks", parts: [
      ["M-2.5 11 L-1.8 2 L-6 -1 L-4 -2 L-1 0 L1 0 L4 -2 L6 -1 L1.8 2 L2.5 11 L6 12 L-6 12 Z", "#8a6238"],
      ["M-5 3 C-10 4 -13 -1 -10 -4 C-12 -8 -7 -11 -4 -9 C-3 -13 4 -13 5 -9 C9 -11 13 -7 10 -4 C13 0 9 4 5 2 C3 4 -3 4 -5 3 Z", "#5f9a48"],
      ["M-6 -5 C-6 -8 -2 -9 -1 -7 C-1 -5 -4 -4 -6 -5 Z M2 -9 C4 -10 7 -8 5 -6 C3 -6 2 -7 2 -9 Z", "#9cc96a"]] },
    waystone: { name: "Waystone", plural: "Waystones", parts: [
      ["M-8 12 L-6 8 L6 8 L8 12 Z", "#6f675b"],
      ["M-5 8 L-4.5 -7 L0 -12 L4.5 -7 L5 8 Z", "#b9b1a2"],
      ["M0 -7 L2.8 -3 L0 1 L-2.8 -3 Z M-1 2 L1 2 L1 6 L-1 6 Z", "#7fe0e0"]] },
    corrupt_waystone: { name: "Corrupt Waystone", plural: "Corrupt Waystones", parts: [
      ["M-8 12 L-6 8 L6 8 L8 12 Z", "#3a2a2e"],
      ["M-5.5 8 L-5 -6 L-2 -12 L-0.8 -3 L-2 1 L0 8 Z M1.4 8 L0.4 1 L1.8 -3 L1 -9 L4.5 -7 L5.5 8 Z", "#241419"],
      ["M-0.8 -3 L1 -9 L1.8 -3 L0.4 1 L1.4 8 L0 8 L-2 1 Z", "#e8321c"]] },
    meteor_crater: { name: "Meteor Crater", plural: "Meteor Craters", parts: [
      ["M-11.5 4 C-11.5 -3.5 11.5 -3.5 11.5 4 C11.5 11.5 -11.5 11.5 -11.5 4 Z", "#7a6650"],
      ["M-8.5 4.6 C-8.5 -0.4 8.5 -0.4 8.5 4.6 C8.5 9 -8.5 9 -8.5 4.6 Z", "#2f2723"],
      ["M-7 2.6 L-5.5 1.6 L-4.6 3 Z M5.2 1.4 L6.8 2.2 L5.6 3.2 Z M-2 8.2 L0 7.4 L1.6 8.4 Z", "#4b6a5c"],
      ["M-3.4 5.6 L-2.6 2.4 L0.4 1.4 L3.2 2.8 L3 5.8 L-0.4 6.8 Z", "#4a4038"],
      ["M1.2 1.8 L9.6 -10.6 L11.8 -9.2 L3 2.6 Z", "#7aa2e2"],
      ["M-1.2 3.6 L0 2.8 L1.2 3.6 L0 4.4 Z M9.6 -12.6 L10.6 -10.6 L12.6 -9.6 L10.6 -8.6 L9.6 -6.6 L8.6 -8.6 L6.6 -9.6 L8.6 -10.6 Z", "#e2f0ff"]] },
    ember_vent: { name: "Ember Vent", plural: "Ember Vents", parts: [
      ["M-11.5 6 C-11.5 -1 11.5 -1 11.5 6 C11.5 12 -11.5 12 -11.5 6 Z", "#3b3330"],
      ["M-9 5.6 C-10 3 -6 1.8 -1 2.2 L1 2.2 C6 1.8 10 3 9 5.6 C10 8.6 -10 8.6 -9 5.6 Z", "#1f1a19"],
      ["M-8.6 5.4 L-5 3.6 L-2 5.2 L1.5 3.2 L5 4.8 L8.8 3.6 L8.4 5.4 L5 6.8 L1.5 5.2 L-2 7.4 L-5 5.6 L-8.2 6.8 Z", "#d2561c"],
      ["M-6.8 5.4 L-5 4.5 L-2 6.1 L1.5 4.2 L5 5.7 L7 4.7 L5 6.1 L1.5 4.9 L-2 6.7 L-5 5.1 Z", "#ffc861"],
      ["M-1.5 1 C-4 0 -3.5 -3.5 -1 -3.5 C-1.5 -6 2 -7 3 -5 C5.5 -5.5 6 -2 3.5 -1.5 C3.5 0.5 0 1.5 -1.5 1 Z", "#8d8781"],
      ["M2 -7.5 C0.5 -8 0.8 -10.5 2.8 -10.5 C3.5 -12.5 6.5 -12 6.3 -10 C8 -9.6 7.5 -7.4 5.8 -7.2 C5 -6.3 3 -6.6 2 -7.5 Z", "#aaa49d"]] },
    dawn_stones: { name: "Dawn Stones", plural: "Dawn Stones", parts: [
      ["M-7 2 C-7 -7.3 7 -7.3 7 2 Z", "#f2b84a"],
      ["M0 -10.5 L1.1 -7.6 L-1.1 -7.6 Z M-7.6 -6.6 L-5 -5.6 L-6 -4.3 Z M7.6 -6.6 L6 -4.3 L5 -5.6 Z M-10.5 -1 L-7.8 -0.6 L-7.8 0.8 Z M10.5 -1 L7.8 0.8 L7.8 -0.6 Z", "#f7d27a"],
      ["M-12 11 L-12 5 C-7 1.5 7 1.5 12 5 L12 11 Z", "#7d776c"],
      ["M-10.4 5.4 L-10.4 -3 L-7 -3.8 L-7 4.2 Z M-5.4 3.6 L-5.4 -0.8 L-2.8 -1.2 L-2.8 3.2 Z M2.8 3.2 L2.8 -1.2 L5.4 -0.8 L5.4 3.6 Z M7 4.2 L7 -3.8 L10.4 -3 L10.4 5.4 Z", "#57524a"],
      ["M-1.4 3 L-1.4 0.6 L0 -0.4 L1.4 0.6 L1.4 3 Z", "#ffd76a"]] },
    ritual_circle: { name: "Ritual Circle", plural: "Ritual Circles", parts: [
      ["M-11 0 C-11 -6.08 -6.08 -11 0 -11 C6.08 -11 11 -6.08 11 0 C11 6.08 6.08 11 0 11 C-6.08 11 -11 6.08 -11 0 Z", "#4a3f55"],
      ["M-7.6 0 C-7.6 -4.2 -4.2 -7.6 0 -7.6 C4.2 -7.6 7.6 -4.2 7.6 0 C7.6 4.2 4.2 7.6 0 7.6 C-4.2 7.6 -7.6 4.2 -7.6 0 Z", "#17111d"],
      ["M0 -10.6 L0.9 -9.3 L0 -8 L-0.9 -9.3 Z M10.6 0 L9.3 0.9 L8 0 L9.3 -0.9 Z M0 10.6 L-0.9 9.3 L0 8 L0.9 9.3 Z M-10.6 0 L-9.3 -0.9 L-8 0 L-9.3 0.9 Z", "#e0642a"],
      ["M-5.8 0 C-3 -4.2 3 -4.2 5.8 0 C3 4.2 -3 4.2 -5.8 0 Z", "#d2561c"],
      ["M-2.5 0 C-2.5 -1.38 -1.38 -2.5 0 -2.5 C1.38 -2.5 2.5 -1.38 2.5 0 C2.5 1.38 1.38 2.5 0 2.5 C-1.38 2.5 -2.5 1.38 -2.5 0 Z", "#ffc861"],
      ["M0 -2.3 C0.9 -1 0.9 1 0 2.3 C-0.9 1 -0.9 -1 0 -2.3 Z", "#1f0d08"]] },
    moonwood: { name: "Moonwood", plural: "Moonwoods", parts: [
      ["M-1.6 11 L-1.2 2 L-5.5 -1.5 L-4.4 -2.6 L-0.6 0 L0.6 0 L4.4 -2.6 L5.5 -1.5 L1.2 2 L1.6 11 L5 12 L-5 12 Z", "#d8d4e4"],
      ["M-4 2.5 C-9.5 3.5 -12 -1.5 -9 -4.5 C-11 -8.5 -6.5 -11.5 -3.5 -9.5 C-2.5 -13.5 3.5 -13.5 4.5 -9.5 C8 -11.5 12 -8 9.5 -4.5 C12 -1 9 3.5 4.5 2 C2.5 3.5 -2.5 3.5 -4 2.5 Z", "#8a5fd6"],
      ["M-6 -5 C-6 -8 -2.5 -8.8 -1.5 -7 C-1.5 -5 -4 -4 -6 -5 Z M2 -8.6 C4 -9.6 7 -7.6 5.2 -5.6 C3.2 -5.6 2 -6.6 2 -8.6 Z M5.6 -1.8 L6.4 -3 L7.2 -1.8 L6.4 -0.6 Z", "#e9d8ff"],
      ["M-8.2 6 L-7.4 4.8 L-6.6 6 L-7.4 7.2 Z M7 7.4 L7.6 6.4 L8.2 7.4 L7.6 8.4 Z", "#ffe9b4"]] },
    tribe_village: { name: "Tribe village", plural: "Tribe villages", parts: [
      ["M-11 10 L0 -9 L11 10 Z", "#c9955c"],
      ["M-4 10 L0 1 L4 10 Z", "#3b2a1c"],
      ["M0 -9 L-4 -13 L-2.8 -13.6 L0 -10.5 L2.8 -13.6 L4 -13 Z", "#e8dcc0"]] },
  };
  /* A ritual circle's runes, Eye and iris in its group's colour (client/map/MapArt RITUAL_EYES), picked by the group its name ends in: "Ritual Circle III (Cold)". */
  const RITUAL = Object.fromEntries(Object.entries({ cold: ["#3a8fd8", "#3a8fd8", "#bfe8ff"], sand: ["#c8921c", "#c8921c", "#ffe08a"],
    forest: ["#8fb02a", "#8fb02a", "#e0f27a"], swamp: ["#3f7a3a", "#3f7a3a", "#9fd08a"], mountain: ["#e0642a", "#d2561c", "#ffc861"],
    plains: ["#9bb894", "#9bb894", "#e6f2dc"] }).map(([g, c]) => [g, { ...MARKS.ritual_circle, parts: MARKS.ritual_circle.parts.map(([d, fill], i) => [d, i >= 2 && i <= 4 ? c[i - 2] : fill]) }]));
  for (const m of [...Object.values(MARKS), ...Object.values(RITUAL)]) m.paths = m.parts.map(([d, fill]) => [new Path2D(d), fill]);
  /** The picture a landmark is drawn with. */
  const markOf = l => { const g = l.kind === "ritual_circle" && /\((\w+)\)$/.exec(l.name || ""); return (g && RITUAL[g[1].toLowerCase()]) || MARKS[l.kind]; };

  function landmarks() {
    const k = Math.min(1.25, Math.max(.7, Math.sqrt(s)));
    for (const l of mapData.landmarks || []) {
      const m = markOf(l);
      const [x, y] = toScreen(l.x + .5, l.z + .5);
      if (!m || x < -30 || y < -30 || x > w + 30 || y > h + 30) continue;
      ctx.save();
      ctx.translate(x, y);
      ctx.scale(k, k);
      ctx.lineJoin = "round";
      ctx.lineWidth = 3.5; ctx.strokeStyle = HALO;
      for (const [p] of m.paths) ctx.stroke(p); // one dark rim round the whole shape, under every fill
      for (const [p, fill] of m.paths) { ctx.fillStyle = fill; ctx.fill(p); }
      ctx.restore();
    }
  }

  /** The landmark within 14 screen pixels of the pointer, or null. */
  function landmarkAt(sx, sy) {
    return (mapData.landmarks || []).find(l => {
      const [x, y] = toScreen(l.x + .5, l.z + .5);
      return MARKS[l.kind] && Math.hypot(x - sx, y - sy) < 14;
    }) || null;
  }

  const markIcon = kind => markSvg(MARKS[kind]);
  const markSvg = m => `<svg class="mark" viewBox="-14 -14 28 28" aria-hidden="true">${m.parts.map(([d, fill]) => `<path d="${d}" fill="${fill}"/>`).join("")}</svg>`;

  function flame(x, y, r) {
    ctx.beginPath();
    ctx.moveTo(x, y - r * 1.25);
    ctx.bezierCurveTo(x + r * .35, y - r * .55, x + r * .9, y - r * .2, x + r * .8, y + r * .35);
    ctx.arc(x, y + r * .3, r * .8, 0, Math.PI);
    ctx.bezierCurveTo(x - r * .9, y - r * .1, x - r * .35, y - r * .5, x - r * .15, y - r * .9);
    ctx.bezierCurveTo(x, y - r * .7, x, y - r * 1, x, y - r * 1.25);
    ctx.closePath();
  }

  /* Campfire: a lone flame. Fire Pit: the flame in a ring of stones; a big pit is drawn larger still. Tribe pits get a ring in the tribe colour. */
  function fires() {
    const tribeColour = id => ((mapData.tribes || []).find(t => t.id === id) || data.tribes.find(t => t.id === id) || {}).colour;
    const zoomed = Math.min(1.4, Math.max(.8, Math.sqrt(s)));
    for (const f of mapData.fires || []) {
      const [x, y] = toScreen(f.x + .5, f.z + .5);
      if (x < -40 || y < -40 || x > w + 40 || y > h + 40) continue;
      const big = f.kind === "big_fire_pit", pit = big || f.kind === "fire_pit";
      const R = (big ? 15 : pit ? 11 : 6) * zoomed;
      if (pit) {
        const c = tribeColour(f.tribe);
        ctx.beginPath(); ctx.arc(x, y, R + 3, 0, Math.PI * 2);
        ctx.fillStyle = HALO; ctx.fill();
        if (c) { ctx.lineWidth = 3; ctx.strokeStyle = c; ctx.beginPath(); ctx.arc(x, y, R + 1.5, 0, Math.PI * 2); ctx.stroke(); }
        const n = big ? 10 : 8;
        for (let i = 0; i < n; i++) {
          const a = i / n * Math.PI * 2;
          ctx.beginPath(); ctx.arc(x + Math.cos(a) * R * .72, y + Math.sin(a) * R * .72, R * (big ? .2 : .23), 0, Math.PI * 2);
          ctx.fillStyle = "#a59c8d"; ctx.fill();
          ctx.lineWidth = 1; ctx.strokeStyle = "#3b332a"; ctx.stroke();
        }
        flame(x, y + R * .08, R * .42);
      } else {
        flame(x, y, R);
        ctx.lineWidth = 3.5; ctx.strokeStyle = HALO; ctx.stroke();
      }
      ctx.fillStyle = "#e2683c"; ctx.fill();
      flame(x, y + (pit ? R * .2 : R * .3), (pit ? R * .42 : R) * .5);
      ctx.fillStyle = "#f2c25a"; ctx.fill();
    }
  }

  function halo(text, x, y, font, fill, align = "left") {
    ctx.font = font; ctx.textAlign = align; ctx.textBaseline = "middle";
    ctx.lineJoin = "round"; ctx.lineWidth = 4.5; ctx.strokeStyle = HALO; ctx.strokeText(text, x, y);
    ctx.fillStyle = fill; ctx.fillText(text, x, y);
  }

  /* Faces the server cut from the skins; null until loaded, a missing one is asked for again after a minute. */
  const faces = new Map();
  function face(uuid) {
    let f = faces.get(uuid);
    if (!f || f.failed && Date.now() - f.failed > 60000) {
      const img = new Image();
      faces.set(uuid, f = { img, ok: false, failed: 0 });
      const mine = f;
      img.onload = () => { mine.ok = true; redraw(); };
      img.onerror = () => { mine.failed = Date.now(); };
      img.src = "/faces/" + encodeURIComponent(uuid) + ".png";
    }
    return f.ok ? f.img : null;
  }

  /* Players: the face (or a dot) in the tribe colour with a pointer for where they face (yaw 0 = south, 90 = west). */
  function players() {
    for (const p of mapData.players || []) {
      const [x, y] = toScreen(p.x, p.z);
      const c = (mapData.tribes || []).find(t => t.id === p.tribe)?.colour || "#ece2cf";
      const a = p.yaw * Math.PI / 180, dx = -Math.sin(a), dy = Math.cos(a);
      ctx.beginPath();
      const far = face(p.uuid) ? 7 : 0;
      ctx.moveTo(x + dx * (17 + far * 1.4), y + dy * (17 + far * 1.4));
      ctx.lineTo(x - dy * 6.5, y + dx * 6.5);
      ctx.lineTo(x + dy * 6.5, y - dx * 6.5);
      ctx.closePath();
      ctx.fillStyle = HALO; ctx.fill();
      ctx.beginPath();
      ctx.moveTo(x + dx * (14.5 + far * 1.4), y + dy * (14.5 + far * 1.4));
      ctx.lineTo(x - dy * 4.5, y + dx * 4.5);
      ctx.lineTo(x + dy * 4.5, y - dx * 4.5);
      ctx.closePath();
      ctx.fillStyle = "#ece2cf"; ctx.fill();
      const img = face(p.uuid);
      if (img) {
        ctx.fillStyle = HALO; ctx.fillRect(x - 12, y - 12, 24, 24);
        ctx.fillStyle = c; ctx.fillRect(x - 10.5, y - 10.5, 21, 21);
        ctx.imageSmoothingEnabled = false; // 8x8 pixels, kept sharp
        ctx.drawImage(img, x - 8, y - 8, 16, 16);
      } else {
        ctx.beginPath(); ctx.arc(x, y, 6.5, 0, Math.PI * 2);
        ctx.fillStyle = c; ctx.fill();
        ctx.lineWidth = 2.5; ctx.strokeStyle = HALO; ctx.stroke();
      }
      halo(p.name, x + (img ? 17 : 12), y - 12, "600 13px " + (sans ||= getComputedStyle(document.body).fontFamily), "#ece2cf");
    }
  }

  /* Tribe names last, on top of everything: a pennant in the tribe colour and the name with a dark halo. */
  function labels() {
    const serif = '600 16px "Palatino Linotype", "Book Antiqua", Palatino, Georgia, serif';
    // villages first and smaller, in italic sand, so a tribe's name wins where they meet
    for (const v of mapData.villages || []) {
      if (!v.label) continue;
      const [x, y] = toScreen(v.label.x, v.label.z);
      if (x > -100 && y > -20 && x < w + 100 && y < h + 20) halo(v.name, x, y, 'italic 500 14px "Palatino Linotype", "Book Antiqua", Palatino, Georgia, serif', SAND, "center");
    }
    for (const t of lands()) {
      if (!t.label) continue;
      let [x, y] = toScreen(t.label.x, t.label.z);
      // The label chunk is often the pit's own chunk: drop the name below the fire instead of over it.
      if ((mapData.fires || []).some(f => { const [fx, fy] = toScreen(f.x + .5, f.z + .5); return Math.abs(fx - x) < 90 && Math.abs(fy - y) < 22; })) y += 34;
      // an NPC village's label is its centre, where its landmark icon stands
      if (t.id.startsWith("npc:") || t.id.startsWith("camp:")) y += 26;
      ctx.font = serif;
      const tw = ctx.measureText(t.name).width, left = x - (tw + 18) / 2;
      ctx.beginPath();
      ctx.moveTo(left, y - 8); ctx.lineTo(left + 11, y - 8); ctx.lineTo(left + 11, y + 8); ctx.lineTo(left + 5.5, y + 4.5); ctx.lineTo(left, y + 8); ctx.closePath();
      ctx.lineWidth = 3.5; ctx.lineJoin = "round"; ctx.strokeStyle = HALO; ctx.stroke();
      ctx.fillStyle = t.colour; ctx.fill();
      halo(t.name, left + 18, y, serif, "#f3ead8");
    }
  }

  function tribeAt(bx, bz) {
    for (const t of lands().reverse()) if (hit.isPointInPath(paths.get(t.id), bx, bz, "evenodd")) return t;
    return null;
  }

  function villageAt(bx, bz) {
    const i = villagePaths.findIndex(p => hit.isPointInPath(p, bx, bz, "evenodd"));
    return i < 0 ? null : mapData.villages[i];
  }

  function readout() {
    if (!mouse) return;
    const [bx, bz] = toBlock(mouse[0], mouse[1]).map(Math.floor);
    $("ro-pos").textContent = `X ${bx}   Z ${bz}`;
    const t = tribeAt(bx + .5, bz + .5), v = t ? null : villageAt(bx + .5, bz + .5);
    const kept = t && loadedPaths.has(t.id) && hit.isPointInPath(loadedPaths.get(t.id), bx + .5, bz + .5) ? `<span class="kept">kept loaded</span>` : "";
    const l = landmarkAt(mouse[0], mouse[1]);
    setHTML($("ro-land"), l ? `${markSvg(markOf(l))}<b>${esc(l.name || MARKS[l.kind].name)}</b><span class="kept">${fmt(l.x)}, ${fmt(l.z)}</span>` : t ? `<span class="swatch" style="background:${esc(t.colour)}"></span><b>${esc(t.name)}</b>${t.id.startsWith("npc:") ? `<span class="kept">tribe village</span>` : t.id.startsWith("camp:") ? `<span class="kept">tribe camp</span>` : kept}`
      : v ? `<span class="swatch village"></span><b>${esc(v.name)}</b><span class="kept">village</span>` : "Unclaimed");
  }

  function renderLegend() {
    const list = mapData.tribes || [], vs = mapData.villages || [];
    const npc = mapData.tribeVillages || [];
    const found = Object.keys(MARKS).filter(k => k !== "tribe_village" && !k.startsWith("capital_")).map(k => [k, (mapData.landmarks || []).filter(l => l.kind === k).length]).filter(([, n]) => n);
    $("legend").hidden = !list.length && !vs.length && !found.length && !npc.length;
    setHTML($("legend"), list.map(t => {
      const n = (data.tribes.find(d => d.id === t.id) || {}).chunks;
      return `<button type="button" data-id="${esc(t.id)}"><span class="swatch" style="background:${esc(t.colour)}"></span>${esc(t.name)}<span class="count">${n == null ? "" : fmt(n) + " ch"}</span></button>`;
    }).join("") + (list.some(t => (t.loaded || []).length) ? `<p class="key"><span class="swatch loaded"></span>Kept loaded (lives on while you're away)</p>` : "")
      + (npc.length ? `<h3>Tribe villages</h3>` + npc.map(t => `<button type="button" data-npc="${esc(t.id)}"><span class="swatch" style="background:${esc(t.colour)}"></span>${esc(t.name)}<span class="count">${fmt(t.label.x)}, ${fmt(t.label.z)}</span></button>`).join("") : "")
      + (vs.length ? `<h3>Villages</h3>` + vs.map((v, i) => `<button type="button" data-village="${i}"><span class="swatch village"></span><i>${esc(v.name)}</i><span class="count">${esc(cap(v.kind))}</span></button>`).join("") : "")
      + (found.length ? `<h3>Places</h3>` + found.map(([k, n]) => `<p class="key">${markIcon(k)}${MARKS[k].plural}<span class="count">${fmt(n)}</span></p>`).join("") : ""));
  }
  $("legend").addEventListener("click", e => {
    const b = e.target.closest("button");
    if (!b) return;
    const v = b.dataset.village != null && (mapData.villages || [])[+b.dataset.village];
    const n = b.dataset.npc && (mapData.tribeVillages || []).find(t => t.id === b.dataset.npc);
    if (v || n) { touched = true; fit(bounds([v || n])); } else fitTribe(b.dataset.id);
  });

  /* input */
  let drag = null;
  canvas.addEventListener("pointerdown", e => {
    canvas.setPointerCapture(e.pointerId);
    drag = { x: e.clientX, y: e.clientY, cx, cz };
    canvas.classList.add("drag");
  });
  canvas.addEventListener("pointermove", e => {
    const r = canvas.getBoundingClientRect();
    mouse = [e.clientX - r.left, e.clientY - r.top];
    if (drag) {
      touched = true;
      anchor = null;
      cx = drag.cx - (e.clientX - drag.x) / s;
      cz = drag.cz - (e.clientY - drag.y) / s;
    }
    redraw();
  });
  const end = () => { drag = null; canvas.classList.remove("drag"); };
  canvas.addEventListener("pointerup", end);
  canvas.addEventListener("pointercancel", end);
  canvas.addEventListener("pointerleave", () => { if (!drag) { mouse = null; $("ro-pos").textContent = "Point at the map"; setHTML($("ro-land"), ""); } });

  function zoomBy(f, sx, sy) {
    touched = true;
    const [bx, bz] = toBlock(sx, sy);
    anchor = { sx, sy, bx, bz };
    target = clamp(target * f);
    redraw();
  }
  canvas.addEventListener("wheel", e => {
    e.preventDefault();
    const r = canvas.getBoundingClientRect();
    zoomBy(Math.exp(-Math.sign(e.deltaY) * Math.min(Math.abs(e.deltaY), 120) / 240), e.clientX - r.left, e.clientY - r.top);
  }, { passive: false });
  canvas.addEventListener("keydown", e => {
    const step = 64 / s;
    const k = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] }[e.key];
    if (k) { e.preventDefault(); touched = true; anchor = null; cx += k[0]; cz += k[1]; redraw(); }
    else if (e.key === "+" || e.key === "=") zoomBy(2, w / 2, h / 2);
    else if (e.key === "-") zoomBy(.5, w / 2, h / 2);
  });
  $("zoom-in").onclick = () => zoomBy(2, w / 2, h / 2);
  $("zoom-out").onclick = () => zoomBy(.5, w / 2, h / 2);
  $("zoom-fit").onclick = () => { touched = false; fitAll(); touched = true; };

  setInterval(redraw, RELOAD); // keeps visible tiles fresh even when nothing moves
  regions();
  setInterval(regions, RETRY);
  return { resize, setData, centre, fitTribe };
})();

showTab();
poll();
