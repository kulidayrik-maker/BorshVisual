/* Borsh Launcher — интерфейс. Работает и внутри pywebview, и просто в браузере (демо-режим). */
"use strict";
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];

const SVG = (p, cls = "") => `<svg viewBox="0 0 24 24" class="${cls}">${p}</svg>`;
const ICON = {
  logo: SVG('<path d="M12 2l2.4 7.6L22 12l-7.6 2.4L12 22l-2.4-7.6L2 12l7.6-2.4z"/>', "f"),
  home: SVG('<path d="M3 11l9-8 9 8"/><path d="M5 10v10h5v-6h4v6h5V10"/>'),
  user: SVG('<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-7 8-7s8 3 8 7"/>'),
  gear: SVG('<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>'),
  folder: SVG('<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>'),
  play: SVG('<path d="M7 4.5v15l13-7.5z"/>'),
  min: SVG('<path d="M5 12h14"/>'),
  x: SVG('<path d="M6 6l12 12M18 6L6 18"/>'),
  clock: SVG('<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>'),
  cube: SVG('<path d="M12 3l8 4.5v9L12 21l-8-4.5v-9z"/><path d="M12 12l8-4.5M12 12v9M12 12L4 7.5"/>'),
  paw: SVG('<circle cx="7" cy="10" r="2"/><circle cx="12" cy="6.5" r="2"/><circle cx="17" cy="10" r="2"/><path d="M12 12c-3 0-5 3-5 5 0 1.8 1.5 2.5 3 2.5 1 0 1.5-.5 2-.5s1 .5 2 .5c1.5 0 3-.7 3-2.5 0-2-2-5-5-5z"/>'),
  upload: SVG('<path d="M12 16V4M7 9l5-5 5 5"/><path d="M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3"/>'),
  spark: SVG('<path d="M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2z"/>'),
  check: SVG('<path d="M5 12.5l4.5 4.5L19 7.5"/>'),
  download: SVG('<path d="M12 4v12M7 11l5 5 5-5"/><path d="M4 19h16"/>'),
};
function paintIcons(root = document) {
  $$("i[data-i]", root).forEach(el => { el.innerHTML = ICON[el.dataset.i] || ""; });
}

const ANIMS = [["idle", "Стойка"], ["walk", "Ходьба"], ["run", "Бег"], ["wave", "Привет"], ["fly", "Полёт"], ["crouch", "Присед"]];
let api = null, S = null, started = false, busy = false, toastTimer = 0;

/* ───────── демо-бэкенд (когда открыто не в лаунчере) ───────── */
const mock = (() => {
  const st = { nick: "Borsh", pet: 1, ram: 4, playtime: 11 * 3600 + 57 * 60, installed: { mc: false, fabric: false, fabricapi: false, mod: true } };
  const ok = v => new Promise(r => setTimeout(() => r(v), 60));
  return {
    init: () => ok({ ...st, version: "1.0.0", skin: window.DEFAULT_SKIN, model: "auto-detect",
      mc_dir: "C:\\Users\\Player\\AppData\\Roaming\\.minecraft", inst_dir: "C:\\Users\\Player\\AppData\\Roaming\\.minecraft\\borsh", mc_found: true,
      mc_version: "1.21.4", fabric_version: "0.16.10", fabric_api: "0.119.2", mod_version: "1.0.0" }),
    status: () => ok({ installed: st.installed }),
    set_nick: n => ok(/^\w{3,16}$/.test(n) ? (st.nick = n, { ok: true, nick: n }) : { ok: false, error: "Ник: 3–16 символов, латиница, цифры и _" }),
    set_pet: i => ok(st.pet = i), set_ram: g => ok(st.ram = g),
    pick_skin: () => ok({ ok: false, cancelled: true }),
    fetch_skin: () => ok({ ok: false, error: "В демо-режиме недоступно" }),
    reset_skin: () => ok({ ok: true, skin: window.DEFAULT_SKIN, model: "auto-detect" }),
    open_folder: () => ok(true), minimize: () => ok(), close: () => ok(),
    launch() {
      let p = 0;
      const t = setInterval(() => {
        p += 4;
        window.onLaunchEvent({ state: "progress", text: p < 50 ? "Скачиваю Minecraft" : "Ставлю Fabric", pct: p });
        if (p >= 100) { clearInterval(t); window.onLaunchEvent({ state: "running" }); }
      }, 120);
      return ok({ ok: true });
    },
  };
})();

/* ───────── утилиты ───────── */
function toast(title, text = "", err = false) {
  const el = $("#toast");
  el.className = "toast show" + (err ? " err" : "");
  el.innerHTML = `<b>${title}</b>${text}`;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove("show"), err ? 7000 : 3200);
}
const fmtTime = s => `${Math.floor(s / 3600)}ч ${Math.floor(s % 3600 / 60)}м`;

function drawAvatar(src) {
  const img = new Image();
  img.onload = () => {
    const c = $("#avatar"), x = c.getContext("2d");
    x.imageSmoothingEnabled = false; x.clearRect(0, 0, 8, 8);
    x.drawImage(img, 8, 8, 8, 8, 0, 0, 8, 8);
    x.drawImage(img, 40, 8, 8, 8, 0, 0, 8, 8);
  };
  img.src = src;
}

function drawPetIcon(canvas, pet) {
  const c = canvas.getContext("2d"), N = canvas.width;
  c.clearRect(0, 0, N, N);
  if (!pet.grid) {
    c.strokeStyle = "#6b6880"; c.lineWidth = 2.5; c.beginPath(); c.arc(N / 2, N / 2, N * .26, 0, 7); c.moveTo(N * .32, N * .68); c.lineTo(N * .68, N * .32); c.stroke();
    return;
  }
  const w = Math.max(...pet.grid.map(r => r.length)), h = pet.grid.length, k = Math.floor((N - 8) / Math.max(w, h));
  const ox = Math.floor((N - w * k) / 2), oy = Math.floor((N - h * k) / 2);
  pet.grid.forEach((row, y) => [...row].forEach((ch, x) => {
    if (pet.pal[ch]) { c.fillStyle = pet.pal[ch]; c.fillRect(ox + x * k, oy + y * k, k, k); }
  }));
}

/* ───────── рендер ───────── */
function renderPets() {
  const list = $("#petList"); list.innerHTML = "";
  PETS.forEach(p => {
    const b = document.createElement("button");
    b.className = "pet" + (p.id === S.pet ? " sel" : "");
    b.innerHTML = `<canvas width="72" height="72"></canvas><div class="tx"><b>${p.name}</b><small>${p.desc}</small></div><span class="tick"><i data-i="check"></i></span>`;
    drawPetIcon($("canvas", b), p);
    b.onclick = async () => {
      S.pet = p.id; await api.set_pet(p.id); BorshViewer.setPet(p.id); renderPets();
    };
    list.appendChild(b);
  });
  paintIcons(list);
  const cur = PETS.find(p => p.id === S.pet);
  $("#petCurrent").textContent = cur && cur.grid ? cur.name : "нет";
}

function renderCards() {
  const i = S.installed, row = $("#cardRow");
  const cards = [
    ["cube", `Minecraft ${S.mc_version}`, i.mc],
    ["spark", `Fabric ${S.fabric_version}`, i.fabric],
    ["download", `Fabric API ${S.fabric_api.split("+")[0]}`, i.fabricapi],
    ["logo", "Borsh Visual", i.mod, !S.mod_found],
  ];
  row.innerHTML = cards.map(([ic, name, ok, bad]) => `
    <div class="mc ${bad ? "bad" : ok ? "ok" : ""}">
      <div class="ico"><i data-i="${ic}"></i></div>
      <div class="tx"><b>${name}</b><small><span class="dot"></span>${bad ? "Мод не найден" : ok ? "Установлено" : "Будет скачано"}</small></div>
    </div>`).join("");
  paintIcons(row);
}

function renderAccount() {
  $("#accountName").textContent = S.nick; $("#tagName").textContent = S.nick; $("#nickInput").value = S.nick;
  $("#playtime").textContent = fmtTime(S.playtime);
}

async function applySkin(skin, model) {
  S.skin = skin;
  await BorshViewer.setSkin(skin, model);
  drawAvatar(skin);
  const m = BorshViewer.model();
  $("#skinModel").textContent = m === "slim" ? "тонкие руки" : "классика";
}

function setView(v) {
  $("#app").dataset.view = v;
  $$(".nav[data-view]").forEach(b => b.classList.toggle("active", b.dataset.view === v));
  if (v !== "settings") requestAnimationFrame(fitCanvas);
}

function fitCanvas() {
  const st = $("#stage"), w = st.clientWidth, h = st.clientHeight;
  if (w > 10 && h > 10) BorshViewer.resize(w, h);
}

/* ───────── запуск игры ───────── */
function setPlay(state, text = "", pct = 0) {
  const b = $("#playBtn");
  b.classList.toggle("busy", state === "busy");
  b.classList.toggle("running", state === "running");
  $("#playFill").style.width = state === "busy" ? pct + "%" : "0";
  $("#playText").textContent = text || "Играть";
  $("#playIcon").style.display = state === "idle" ? "" : "none";
}

window.onLaunchEvent = async e => {
  if (e.state === "progress") setPlay("busy", `${e.text} · ${Math.round(e.pct)}%`, e.pct);
  else if (e.state === "running") { setPlay("running", "Игра запущена"); refreshStatus(); }
  else if (e.state === "closed") {
    busy = false; setPlay("idle");
    if (typeof e.playtime === "number") { S.playtime = e.playtime; renderAccount(); }
  } else if (e.state === "error") {
    busy = false; setPlay("idle"); toast("Не удалось запустить", e.text || "", true); refreshStatus();
  }
};

async function refreshStatus() {
  const r = await api.status(); S.installed = r.installed; S.mod_found = r.mod_found !== false; renderCards();
}

/* ───────── старт ───────── */
async function start(a) {
  api = a; paintIcons();
  S = await api.init();
  $("#ver").textContent = S.version;
  $("#mcDir").textContent = S.mc_dir + (S.mc_found ? "" : "  (будет создана)");
  $("#instDir").textContent = S.inst_dir;
  $("#ram").value = S.ram; $("#ramVal").textContent = S.ram;
  S.mod_found = S.mod_found !== false;

  BorshViewer.init($("#skinCanvas"), $("#stage").clientWidth || 600, $("#stage").clientHeight || 400);
  await applySkin(S.skin, S.model);
  BorshViewer.setPet(S.pet);
  new ResizeObserver(fitCanvas).observe($("#stage")); fitCanvas();

  renderAccount(); renderPets(); renderCards();

  $("#animChips").innerHTML = ANIMS.map(([k, n], i) => `<button class="achip${i ? "" : " sel"}" data-a="${k}">${n}</button>`).join("");
  $$("#animChips .achip").forEach(b => b.onclick = () => {
    $$("#animChips .achip").forEach(x => x.classList.toggle("sel", x === b)); BorshViewer.setAnim(b.dataset.a);
  });
  $("#spin").onchange = e => BorshViewer.setSpin(e.target.checked);

  $$(".nav[data-view]").forEach(b => b.onclick = () => setView(b.dataset.view));
  $("#tagGear").onclick = () => setView("skin");
  $("#accountBtn").onclick = () => { setView("settings"); $("#nickInput").focus(); $("#nickInput").select(); };
  $("#btnMin").onclick = () => api.minimize(); $("#btnClose").onclick = () => api.close();
  ["#btnFolder", "#btnFolder2", "#btnFolder3"].forEach(s => $(s).onclick = () => api.open_folder());

  $("#btnNickSave").onclick = async () => {
    const r = await api.set_nick($("#nickInput").value.trim());
    if (!r.ok) return toast("Ник не подошёл", r.error, true);
    S.nick = r.nick; renderAccount(); toast("Ник сохранён", r.nick);
  };
  $("#nickInput").onkeydown = e => { if (e.key === "Enter") $("#btnNickSave").click(); };
  $("#ram").oninput = e => { $("#ramVal").textContent = e.target.value; };
  $("#ram").onchange = e => api.set_ram(+e.target.value);

  const skinResult = async (r, okText) => {
    if (r.cancelled) return;
    if (!r.ok) return toast("Скин не загрузился", r.error || "", true);
    await applySkin(r.skin, r.model); toast(okText);
  };
  $("#btnSkinFile").onclick = async () => skinResult(await api.pick_skin(), "Скин загружен");
  $("#btnSkinNick").onclick = async () => {
    const n = $("#skinNick").value.trim(); if (!n) return;
    const b = $("#btnSkinNick"); b.textContent = "…";
    const r = await api.fetch_skin(n); b.textContent = "Взять";
    await skinResult(r, `Скин ${n} загружен`);
    if (r.ok && r.nick) { S.nick = r.nick; renderAccount(); }
  };
  $("#skinNick").onkeydown = e => { if (e.key === "Enter") $("#btnSkinNick").click(); };
  $("#btnSkinReset").onclick = async () => skinResult(await api.reset_skin(), "Стандартный скин");

  $("#playBtn").onclick = async () => {
    if (busy) return;
    busy = true; setPlay("busy", "Подготовка…", 2);
    const r = await api.launch();
    if (!r.ok) { busy = false; setPlay("idle"); toast("Не удалось запустить", r.error || "", true); }
  };
  refreshStatus();
}

window.addEventListener("pywebviewready", () => { if (!started) { started = true; start(window.pywebview.api); } });
setTimeout(() => { if (!started && !window.pywebview) { started = true; start(mock); } }, 350);
