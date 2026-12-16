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
  users: SVG('<path d="M16 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="10" cy="7" r="4"/><path d="M20 8v6M23 11h-6"/>'),
  userPlus: SVG('<path d="M15 21v-2a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M19 8v6M22 11h-6"/>'),
  search: SVG('<circle cx="10.8" cy="10.8" r="6.8"/><path d="m16 16 5 5"/>'),
  music: SVG('<path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/>'),
  layers: SVG('<path d="m12 3 9 5-9 5-9-5 9-5z"/><path d="m3 12 9 5 9-5M3 16l9 5 9-5"/>'),
};
function paintIcons(root = document) {
  $$("i[data-i]", root).forEach(el => { el.innerHTML = ICON[el.dataset.i] || ""; });
}

const ANIMS = [["idle", "Стойка"], ["walk", "Ходьба"], ["run", "Бег"], ["wave", "Привет"], ["fly", "Полёт"], ["crouch", "Присед"]];
const COSMETICS = [
  { id: 0, icon: "○", asset: "assets/cosmetics/none.svg", name: "Без эффекта", desc: "Обычный внешний вид" },
  { id: 1, icon: "◉", asset: "assets/cosmetics/halo.svg", name: "Гало", desc: "Светящееся кольцо над головой" },
  { id: 2, icon: "✧", asset: "assets/cosmetics/wings.svg", name: "Крылья", desc: "3D-крылья за спиной, три стиля" },
  { id: 3, icon: "♨", asset: "assets/cosmetics/aura.svg", name: "Аура", desc: "Мягкое пламя вокруг персонажа" },
  { id: 4, icon: "♥", asset: "assets/cosmetics/hearts.svg", name: "Сердца", desc: "Летающие сердечки" },
  { id: 5, icon: "⚡", asset: "assets/cosmetics/sparks.svg", name: "Искры", desc: "Электрические вспышки" },
];
COSMETICS.forEach((x,i) => { x.category = i === 2 ? "wings" : [4,5].includes(i) ? "trail" : i === 0 ? "all" : "halo"; x.rarity = i === 0 ? "БАЗОВАЯ" : i === 2 ? "ЛЕГЕНДАРНАЯ" : "ЭПИЧЕСКАЯ"; });
let api = null, S = null, started = false, busy = false, toastTimer = 0;

/* ───────── демо-бэкенд (когда открыто не в лаунчере) ───────── */
const mock = (() => {
  const st = { nick: "Borsh", pet: 0, cosmetic: 0, model_cosmetic: 0, kill_effect: "", ram: 4, playtime: 11 * 3600 + 57 * 60, friends: [], installed: { mc: false, fabric: false, fabricapi: false, mod: true } };
  const ok = v => new Promise(r => setTimeout(() => r(v), 60));
  return {
    init: () => ok({ ...st, account_status:{required:false,authenticated:true,username:"Demo"}, version: "3.1.24-v25.12", skin: window.DEFAULT_SKIN, model: "auto-detect",
      mc_dir: "C:\\Users\\Player\\AppData\\Roaming\\.minecraft", inst_dir: "C:\\Users\\Player\\AppData\\Roaming\\.minecraft\\borsh", mc_found: true,
      mc_version: "1.21.4", fabric_version: "0.16.10", fabric_api: "0.119.2", mod_version: "1.8.32-v25.12", installed_mod_version: "1.8.32-v25.12", mod_needs_update: false }),
    status: () => ok({ installed: st.installed }),
    set_nick: n => ok(/^\w{3,16}$/.test(n) ? (st.nick = n, { ok: true, nick: n }) : { ok: false, error: "Ник: 3–16 символов, латиница, цифры и _" }),
    account_status: () => ok({required:true,authenticated:false,username:"",server_configured:false}),
    set_auth_server_url: () => ok({ok:false,error:"Настройка сервера доступна только в установленном лаунчере."}),
    auth_server_url: () => ok({url:""}),
    set_account_website_url: () => ok({ok:false,error:"Настройка сайта доступна только в установленном лаунчере."}),
    account_website_url: () => ok({url:""}),
    open_account_website: () => ok({ok:false,error:"Сайт аккаунтов доступен после настройки."}),
    login_account: () => ok({ok:false,error:"Вход доступен только в установленном лаунчере."}),
    logout_account: () => ok({ok:true}),
    change_account_password: () => ok({ok:false,error:"Смена пароля доступна только в установленном лаунчере."}),
    friend_code: () => ok({ok:false,error:"Код доступен только в установленном лаунчере."}),
    profiles: () => ok({ok:true,profiles:[{nick:st.nick,active:true,type:"Offline",profile_type:"offline"}]}),
    microsoft_auth_status: () => ok({configured:false,signed_in:false,active:false,name:"",client_id:"",type:"Offline"}),
    set_microsoft_client_id: () => ok({ok:false,error:"Microsoft OAuth доступен только в установленном приложении."}),
    login_microsoft: () => ok({ok:false,error:"Microsoft-вход доступен только в установленном приложении."}),
    use_microsoft_account: () => ok({ok:false,error:"В демо-режиме нет Microsoft-сессии."}),
    logout_microsoft: () => ok({ok:true,nick:st.nick,profiles:[{nick:st.nick,active:true,type:"Offline",profile_type:"offline"}]}),
    add_profile: n => ok({ok:false,error:"Добавление профилей доступно в приложении."}),
    select_profile: n => ok({ok:false,error:"Переключение профилей доступно в приложении."}),
    remove_profile: n => ok({ok:false,error:"Удаление профилей доступно в приложении."}),
    set_pet: i => ok((st.pet = i, i > 0 ? (st.cosmetic = 0, st.model_cosmetic = 0) : 0)),
    set_cosmetic: i => ok((st.cosmetic = i, i > 0 ? (st.pet = 0, st.model_cosmetic = 0) : 0)),
    set_model_cosmetic: i => ok((st.model_cosmetic = i, i > 0 ? (st.pet = 0, st.cosmetic = 0) : 0)), set_kill_effect: v => ok(st.kill_effect = v), preview_kill_effect: () => ok(true), set_ram: g => ok(st.ram = g),
    pick_skin: () => ok({ ok: false, cancelled: true }),
    fetch_skin: () => ok({ ok: false, error: "В демо-режиме недоступно" }),
    friends: () => ok({ ok: true, friends: [...st.friends] }),
    add_friend: n => ok(!/^[A-Za-z0-9_]{3,16}$/.test(n) ? { ok: false, error: "Ник: 3–16 символов, латиница, цифры и _" } : n.toLowerCase() === st.nick.toLowerCase() ? { ok: false, error: "Нельзя добавить самого себя" } : st.friends.some(x => x.toLowerCase() === n.toLowerCase()) ? { ok: false, error: "Этот игрок уже в друзьях" } : (st.friends.push(n), { ok: true, friends: [...st.friends] })),
    remove_friend: n => ok((st.friends = st.friends.filter(x => x.toLowerCase() !== n.toLowerCase()), { ok: true, friends: [...st.friends] })),
    reset_skin: () => ok({ ok: true, skin: window.DEFAULT_SKIN, model: "auto-detect" }),
    search_music: () => ok({ok:true}), get_media_status: () => ok({title:"",artist:"",playing:false,position_seconds:0,duration_seconds:0,cover_data:""}), search_synced_lyrics: () => ok({ok:true,results:[]}), save_synced_lyrics: () => ok({ok:false,error:"Сохранение синхронизации доступно в лаунчере."}),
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
    [$("#avatar"), $("#avatarSkinThumb")].filter(Boolean).forEach(c => {
      const x = c.getContext("2d");
      x.imageSmoothingEnabled = false; x.clearRect(0, 0, c.width, c.height);
      x.drawImage(img, 8, 8, 8, 8, 0, 0, c.width, c.height);
      x.drawImage(img, 40, 8, 8, 8, 0, 0, c.width, c.height);
    });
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
      // One visible cosmetic at a time. Choosing a legacy pet clears the imported 3D item
      // and the old cosmetic-effect slot before applying the pet.
      if (p.id > 0) {
        if (Number(S?.model_cosmetic || 0)) {
          const cleared = await api.set_model_cosmetic(0);
          if (cleared && cleared.ok === false) return toast("Не удалось снять 3D-косметику", cleared.error || "", true);
          S.model_cosmetic = 0;
        }
        // Clear an unsaved catalogue try-on as well; only the item selected below remains visible.
        BorshViewer.clearModelCosmetic();
        modelCatalogSelected = 0;
        BorshViewer.setWings(-1);
        S.cosmetic = 0;
        await api.set_cosmetic(0);
        BorshViewer.setWings(-1);
      }
      S.pet = p.id;
      await api.set_pet(p.id);
      BorshViewer.setPet(p.id);
      renderPets(); renderCosmetics(); renderCatalog();
    };
    list.appendChild(b);
  });
  paintIcons(list);
  const cur = PETS.find(p => p.id === S.pet);
  $("#petCurrent").textContent = cur && cur.grid ? cur.name : "нет";
}

function renderCosmetics() {
  const list = $("#cosmeticList"); list.innerHTML = "";
  COSMETICS.forEach(item => {
    const b = document.createElement("button");
    b.className = "pet" + (item.id === S.cosmetic ? " sel" : "");
    b.innerHTML = `<span class="cosmetic-icon">${item.icon}</span><div class="tx"><b>${item.name}</b><small>${item.desc}</small></div><span class="tick"><i data-i="check"></i></span>`;
    b.onclick = async () => {
      // Legacy effects share the same equipment slot as Pulse 3D cosmetics.
      if (item.id > 0) {
        if (Number(S?.model_cosmetic || 0)) {
          const cleared = await api.set_model_cosmetic(0);
          if (cleared && cleared.ok === false) return toast("Не удалось снять 3D-косметику", cleared.error || "", true);
          S.model_cosmetic = 0;
        }
        // Clear an unsaved catalogue try-on as well before applying a legacy effect.
        BorshViewer.clearModelCosmetic();
        modelCatalogSelected = 0;
        BorshViewer.setWings(-1);
        S.pet = 0;
        await api.set_pet(0);
        BorshViewer.setPet(0);
      }
      S.cosmetic = item.id;
      await api.set_cosmetic(item.id);
      renderCosmetics(); renderPets(); renderCatalog();
      toast("Косметика выбрана", item.name);
    };
    list.appendChild(b);
  });
  paintIcons(list);
  const current = COSMETICS.find(item => item.id === S.cosmetic);
  $("#cosmeticCurrent").textContent = current ? current.name : "нет";
}


function renderKillEffects() {
  const active = S.kill_effect === "SHAHED";
  $("#killSelect").textContent = active ? "Отключить эффект" : "Выбрать эффект";
  $("#killStatus").textContent = active ? "Активен: SHAHED" : "Не выбран";
  $("#shahedCard").classList.toggle("selected", active);
}

function renderCards() {
  const i = S.installed, row = $("#cardRow");
  const modTitle = S.mod_version ? `Borsh Visual ${S.mod_version}` : "Borsh Visual";
  const rendererConflicts = Array.isArray(S.mod_renderer_duplicate_files) ? S.mod_renderer_duplicate_files : [];
  const modState = rendererConflicts.length
    ? `Найдены конфликтующие рендереры (${rendererConflicts.length}) · будут сохранены в резервную папку при запуске`
    : !S.mod_found ? "В комплекте лаунчера мод не найден" : S.mod_needs_update ? `Обновится при запуске · сейчас ${S.installed_mod_version || "не установлен"}` : `Установлено · SHA ${S.mod_sha256 || "OK"}`;
  const cards = [
    ["cube", `Minecraft ${S.mc_version}`, i.mc],
    ["spark", `Fabric ${S.fabric_version}`, i.fabric],
    ["download", `Fabric API ${S.fabric_api.split("+")[0]}`, i.fabricapi],
    ["logo", modTitle, i.mod, !S.mod_found, modState],
  ];
  row.innerHTML = cards.map(([ic, name, ok, bad, detail]) => `
    <div class="mc ${bad ? "bad" : ok ? "ok" : ""}">
      <div class="ico"><i data-i="${ic}"></i></div>
      <div class="tx"><b>${name}</b><small><span class="dot"></span>${detail || (bad ? "Мод не найден" : ok ? "Установлено" : "Будет скачано")}</small></div>
    </div>`).join("");
  paintIcons(row);
}

function renderAccount() {
  const borshSignedIn = Boolean(S.account_status && S.account_status.authenticated);
  $("#accountName").textContent = borshSignedIn ? (S.account_status.username || "Аккаунт") : "Войти";
  $("#accountBtn").title = borshSignedIn ? `Аккаунт Borsh: ${S.account_status.username}` : "Войти в аккаунт Borsh";
  $("#tagName").textContent = S.nick;
  $("#nickInput").value = S.nick;
  const profileName = $("#profileNick");
  const profileInput = $("#profileNickInput");
  if (profileName) profileName.textContent = S.nick;
  if (profileInput && document.activeElement !== profileInput) profileInput.value = S.nick;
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
  const skinCanvas=$("#skinCanvas"), accountPreview=$("#accountPreview"), catalogPreview=$("#catalogPreviewModel"), stage=$("#stage");
  const host = v === "accounts" ? accountPreview : v === "cosmetics" ? catalogPreview : stage;
  if (host && skinCanvas.parentElement !== host) host.appendChild(skinCanvas);
  requestAnimationFrame(()=>{if(host&&host.clientWidth>0&&host.clientHeight>0)BorshViewer.resize(host.clientWidth,host.clientHeight);});
  $$(".nav[data-view]").forEach(b => b.classList.toggle("active", b.dataset.view === v));
  if (v === "friends") refreshFriends();
  if (v === "cosmetics") { renderCosmetics(); renderCatalog(); }
  if (v === "killfx") renderKillEffects();
  syncWings();
  if (v === "accounts") renderProfile();
  if (v === "mods") renderMods();
  if (v === "instances") renderInstances();
  if (v === "music") refreshMusic();
  if (!["settings","friends","cosmetics","accounts","mods","killfx","instances","assistant","music"].includes(v)) requestAnimationFrame(fitCanvas);
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, ch => ({"&":"&amp;", "<":"&lt;", ">":"&gt;", "\"":"&quot;", "'":"&#39;"}[ch]));
}


let wingStyle = 0;
function syncWings() {
  if (!window.BorshViewer || !BorshViewer.setWings) return;
  const inCatalog = $("#app").dataset.view === "cosmetics";
  const importedSelected = Number(S?.model_cosmetic||0)>0;
  const importedPreview = Number(modelCatalogSelected||0)>0 || !!BorshViewer.hasModelCosmetic?.();
  const anyImported = importedSelected || importedPreview;
  // A single wearable slot is shared by imported models, legacy pets and procedural wings.
  const legacyPet = Number(S?.pet||0)>0;
  const legacyCosmetic = Number(S?.cosmetic||0)>0;
  const showLegacyWings = !inCatalog && !anyImported && !legacyPet && S.cosmetic === 2;
  BorshViewer.setWings(showLegacyWings ? wingStyle : -1);
  if(inCatalog || anyImported || legacyCosmetic) BorshViewer.setPet(0);
  const pill = $("#tryonPill");
  if (pill) { const it = COSMETICS.find(x => x.id === catalogSelected); const show = inCatalog && it && it.id !== 0 && it.id !== S.cosmetic; pill.hidden = !show; if (show) pill.textContent = "Примерка: " + it.name; }
  const ws = $("#wingStyles");
  if (ws) {
    ws.hidden = !(inCatalog && catalogSelected === 2);
    if (!ws.hidden) { ws.innerHTML = BorshViewer.WING_STYLES.map((n, i) => `<button class="wing-chip${i === wingStyle ? " on" : ""}" data-w="${i}">${n}</button>`).join(""); $$(".wing-chip", ws).forEach(b => b.onclick = () => { wingStyle = +b.dataset.w; BorshViewer.setWings(-1); syncWings(); }); }
  }
}
let catalogFilter = "all", modFilter = "all", catalogSelected = 0;
let pulseModelItems = [], pulseModelsLoaded = false, modelCatalogSelected = 0;
// Serialize equipment writes so rapid clicks always leave the last clicked item equipped.
let wearableQueue = Promise.resolve();
let wearableRequestToken = 0;
const MODEL_CATEGORY = {wings:"Крылья",hat:"Головные аксессуары",bodywear:"Рюкзаки и аксессуары",pet:"Питомцы"};
const MODEL_ICON = {wings:"🪽",hat:"👑",bodywear:"🎒",pet:"🐾"};
async function loadPulseModelCatalog(){
  if(pulseModelsLoaded)return pulseModelItems;
  try{
    const response=await fetch("assets/cosmetics/pulse-model-catalog.json",{cache:"no-store"});
    if(!response.ok)throw new Error(`HTTP ${response.status}`);
    const data=await response.json();
    pulseModelItems=Array.isArray(data.items)?data.items:[];
    pulseModelsLoaded=true;
    // Show an equipped model only. Never auto-preview the first catalogue entry:
    // otherwise opening the page can look like several random accessories appeared.
    modelCatalogSelected=Number(S?.model_cosmetic||0);
    if(modelCatalogSelected){const saved=pulseModelItems.find(x=>x.id===modelCatalogSelected);if(saved){BorshViewer.setPet(0);BorshViewer.setWings(-1);BorshViewer.setModelCosmetic(saved);}else BorshViewer.clearModelCosmetic();}
    else BorshViewer.clearModelCosmetic();
    return pulseModelItems;
  }catch(error){console.error("Pulse model catalog unavailable",error);toast("Каталог 3D-моделей", "Не удалось загрузить каталог моделей.", true);return [];}
}
function modelCosmeticDescription(item){return `${MODEL_CATEGORY[item.type]||"3D-косметика"} · автор: ${item.author||"не указан"}`;}
function enqueueWearableWrite(task){
  const next=wearableQueue.then(task,task);
  wearableQueue=next.catch(()=>{});
  return next;
}
async function equipModelCosmetic(item){
  if(!item||!Number.isFinite(Number(item.id)))return;
  const token=++wearableRequestToken;
  modelCatalogSelected=Number(item.id);
  // Instant local preview; the same click also writes the selected model to the
  // launcher config consumed by the Minecraft mod. No second Apply action.
  if(window.BorshViewer?.setModelCosmetic){
    BorshViewer.setPet(0);BorshViewer.setWings(-1);BorshViewer.setModelCosmetic(item);
  }
  const stateEl=$('#catalogSelectedState');
  if(stateEl)stateEl.textContent='Надеваем автоматически…';
  const removeButton=$('#catalogRemove');if(removeButton)removeButton.hidden=false;
  try{
    await enqueueWearableWrite(async()=>{
      const result=await api.set_model_cosmetic(Number(item.id));
      if(result&&result.ok===false)throw new Error(result.error||'Не удалось сохранить косметику');
      S.model_cosmetic=Number(item.id);S.pet=0;S.cosmetic=0;
      if(result?.restart_required)window.__wearableRendererRestartRequired=Boolean(window.__wearableRendererRestartRequired||result?.restart_required);
    });
    if(token===wearableRequestToken){
      S.model_cosmetic=Number(item.id);S.pet=0;S.cosmetic=0;
      if(window.BorshViewer?.setModelCosmetic){BorshViewer.setPet(0);BorshViewer.setWings(-1);BorshViewer.setModelCosmetic(item);}
      toast(window.__wearableRendererRestartRequired?'Нужен перезапуск Minecraft':'Косметика надета',
        window.__wearableRendererRestartRequired
          ? `${item.name} сохранён. Конфликтующий рендерер убран из папки модов, но уже загруженный мод выгрузится только после полного перезапуска игры.`
          : `${item.name}. Предыдущий предмет заменён.`);
      window.__wearableRendererRestartRequired=false;
      renderCatalog();renderPets();renderCosmetics();syncWings();
    }
  }catch(error){
    if(token===wearableRequestToken){
      toast('Не удалось надеть косметику',String(error?.message||error),true);
      const activeId=Number(S?.model_cosmetic||0);
      modelCatalogSelected=activeId;
      const active=pulseModelItems.find(x=>Number(x.id)===activeId);
      if(active&&window.BorshViewer?.setModelCosmetic)BorshViewer.setModelCosmetic(active);
      else if(window.BorshViewer?.clearModelCosmetic)BorshViewer.clearModelCosmetic();
      renderCatalog();
    }
  }
}
async function removeEquippedCosmetic(){
  const token=++wearableRequestToken;
  const button=$('#catalogRemove');if(button)button.disabled=true;
  try{
    await enqueueWearableWrite(async()=>{
      const result=await api.set_model_cosmetic(0);
      if(result&&result.ok===false)throw new Error(result.error||'Не удалось снять предмет');
      if(result?.restart_required)window.__wearableRendererRestartRequired=true;
      // The Python bridge clears all three legacy slots and the Minecraft config file.
      S.model_cosmetic=0;S.pet=0;S.cosmetic=0;
    });
    if(token===wearableRequestToken){
      modelCatalogSelected=0;S.model_cosmetic=0;S.pet=0;S.cosmetic=0;
      if(window.BorshViewer){BorshViewer.clearModelCosmetic();BorshViewer.setPet(0);BorshViewer.setWings(-1);}
      renderCatalog();renderPets();renderCosmetics();syncWings();
      toast(window.__wearableRendererRestartRequired?'Нужен перезапуск Minecraft':'Косметика снята',
        window.__wearableRendererRestartRequired
          ? 'Конфликтующий рендерер убран из папки модов. Уже загруженный мод отключится после полного перезапуска игры.'
          : 'С персонажа убран выбранный предмет.');
      window.__wearableRendererRestartRequired=false;
    }
  }catch(error){
    if(token===wearableRequestToken)toast('Не удалось снять косметику',String(error?.message||error),true);
  }finally{if(button)button.disabled=false;}
}
function renderCatalog(){
  const grid=$('#catalogGrid');if(!grid)return;
  loadPulseModelCatalog().then(()=>{
    const q=($('#cosmeticSearch')?.value||'').trim().toLocaleLowerCase('ru');
    let items=pulseModelItems.filter(x=>(catalogFilter==='all'||x.type===catalogFilter)&&(!q||(x.name+' '+(x.author||'')).toLocaleLowerCase('ru').includes(q)));
    if($('#cosmeticSort')?.value==='az')items.sort((a,b)=>a.name.localeCompare(b.name,'ru'));
    const activeId=Number(S?.model_cosmetic||0);
    $('#catalogCount').textContent=`${items.length} / ${pulseModelItems.length} моделей`;
    grid.innerHTML=items.map(x=>`<button class="cosmetic-card model-card${x.id===activeId?' equipped':''}${x.id===modelCatalogSelected?' focused':''}" data-model-id="${x.id}"><span class="model-card-art">${MODEL_ICON[x.type]||'◆'}</span><span class="cosmetic-card-meta"><span class="model-card-type">${escapeHtml(MODEL_CATEGORY[x.type]||x.type)}</span><span class="cosmetic-unlocked">3D MODEL</span></span><b>${escapeHtml(x.name)}</b><small>${escapeHtml(x.author||'Автор не указан')}</small><span class="cosmetic-card-foot">${x.id===activeId?'✓ Надето':'Надеть'}<i>›</i></span></button>`).join('')||`<div class="empty-state">Ничего не найдено. Попробуй другой запрос.</div>`;
    $$('.model-card',grid).forEach(b=>b.onclick=()=>{
      const item=pulseModelItems.find(x=>Number(x.id)===Number(b.dataset.modelId));
      if(!item)return;
      modelCatalogSelected=Number(item.id);
      updateCatalogPreview();renderCatalog();
      equipModelCosmetic(item);
    });
    updateCatalogPreview();
  }).catch(error=>console.error('Borsh cosmetic catalogue render failed',error));
}
function updateCatalogPreview(){
  const item=pulseModelItems.find(x=>Number(x.id)===Number(modelCatalogSelected));
  const activeId=Number(S?.model_cosmetic||0);
  const removeButton=$('#catalogRemove');
  if(removeButton)removeButton.hidden=!(activeId||modelCatalogSelected);
  if(!item){
    $('#catalogSelectedName').textContent='Ничего не выбрано';
    $('#catalogSelectedDesc').textContent='Выбери один предмет. При выборе он сразу заменит предыдущий.';
    const active=pulseModelItems.find(x=>Number(x.id)===activeId);
    $('#catalogSelectedState').textContent=active?`Надето: ${active.name}`:'Все предметы сняты';
    if(!activeId&&window.BorshViewer?.clearModelCosmetic)BorshViewer.clearModelCosmetic();
    return;
  }
  $('#catalogSelectedName').textContent=item.name;
  $('#catalogSelectedDesc').textContent=modelCosmeticDescription(item);
  $('#catalogSelectedState').textContent=item.id===activeId?'Надето в лаунчере и игре':'Предмет выбран — автоматически надеваем…';
  if(window.BorshViewer?.setModelCosmetic){BorshViewer.setPet(0);BorshViewer.setWings(-1);BorshViewer.setModelCosmetic(item);}
}
// The only explicit equipment action left is removing the currently equipped item.
const catalogRemoveButton=$('#catalogRemove');
if(catalogRemoveButton)catalogRemoveButton.addEventListener('click',removeEquippedCosmetic);

async function renderProfile() {
  const borshAuth=api.account_status?await api.account_status():{authenticated:false,username:""};
  const borshName=$("#borshAccountName"), borshCode=$("#borshAccountToken");
  if(borshName)borshName.textContent=borshAuth.authenticated?borshAuth.username:"Не выполнен вход";
  const tokenResult=api.friend_code?await api.friend_code():{ok:false};
  if(borshCode)borshCode.textContent=tokenResult.ok?tokenResult.code:"Войди, чтобы получить код друга";
  const n=S.nick||"Player";
  $("#profileNick").textContent=n;
  $("#profileNickInput").value=n;
  const previewNick=$("#catalogPreviewNick"); if(previewNick) previewNick.textContent=n;
  const r=api.profiles?await api.profiles():{profiles:[{nick:n,active:true,type:"Offline",profile_type:"offline"}]};
  const profiles=r.profiles||[{nick:n,active:true,type:"Offline",profile_type:"offline"}];
  $("#accountProfiles").innerHTML=profiles.map(p=>`<button class="account-profile${p.active?" active":""}" data-profile="${escapeHtml(p.nick)}" data-profile-type="${escapeHtml(p.profile_type||"offline")}"><span class="mini-avatar">${escapeHtml(p.nick.slice(0,1).toUpperCase())}</span><span><b>${escapeHtml(p.nick)}</b><small>${p.active?"Текущий профиль":p.type||"Offline"}</small></span>${p.active?'<i class="profile-check" data-i="check"></i>':'<small>Выбрать</small>'}</button>`).join("");
  paintIcons($("#accountProfiles"));
  $$("#accountProfiles [data-profile]").forEach(b=>b.onclick=async()=>{
    if(b.classList.contains("active"))return;
    const x=b.dataset.profileType==="microsoft"?await api.use_microsoft_account():await api.select_profile(b.dataset.profile);
    if(!x.ok)return toast("Не удалось переключить",x.error||"",true);
    S.nick=x.nick;renderAccount();await renderProfile();toast("Аккаунт выбран",x.nick);
  });
  const auth=api.microsoft_auth_status?await api.microsoft_auth_status():(S.auth||{});
  const clientField=$("#microsoftClientId");
  if(clientField&&document.activeElement!==clientField)clientField.value=auth.client_id||"";
  $("#microsoftAuthTitle").textContent=auth.active?`Microsoft: ${auth.name}`:auth.signed_in?`Microsoft сохранён: ${auth.name}`:"Вход Microsoft";
  $("#microsoftAuthText").textContent=auth.active?"Используется Microsoft-сессия. При запуске токен обновляется автоматически.":auth.signed_in?"Аккаунт сохранён. Нажми на его карточку выше, чтобы сделать его активным.":"Для серверов с online-mode нужен Microsoft-аккаунт с Minecraft Java Edition. Пароль вводится только на официальной странице Microsoft.";
  $("#logoutMicrosoftBtn").hidden=!auth.signed_in;
  $("#loginMicrosoftBtn").textContent=auth.signed_in?"Войти / обновить":"Войти через Microsoft";
  $("#accountSessionLabel").textContent=auth.active?"Microsoft · Online":"Локальный профиль · Offline";
  const offlineEdit=auth.active;
  $("#profileNickInput").disabled=offlineEdit;
  $("#profileNickSave").disabled=offlineEdit;
  if(offlineEdit)$("#profileNickInput").title="Для Microsoft-профиля ник задаётся в Minecraft и не редактируется вручную.";
}
let modsSource = "modrinth";
async function renderMods() {
  const caption = $("#modsSourceCaption");
  if (modsSource !== "local") {
    caption.textContent = modsSource === "modrinth" ? "Каталог Modrinth · поиск по Minecraft и Fabric" : "CurseForge: каталог пока не подключён";
    if (modsSource === "curseforge") {
      $("#modsList").innerHTML = `<div class="empty-state">Для CurseForge требуется API-ключ разработчика. Переключись на Modrinth — его каталог доступен без ключа.</div>`;
      $("#modsCount").textContent = "Каталог";
      return;
    }
    const q = (($("#modSearch")?.value || "").trim());
    $("#modsList").innerHTML = `<div class="empty-state">${q ? "Ищу моды в Modrinth…" : "Загружаю популярные моды…"}</div>`;
    try {
      const version = $("#modGameVersion")?.value || "1.21.4";
      const categoryFacet = modFilter === "core" ? ["categories:library"] : modFilter === "visual" ? ["categories:decoration"] : null;
      const facetGroups = [["versions:"+version],["categories:fabric"]];
      if(categoryFacet) facetGroups.push(categoryFacet);
      const facets = encodeURIComponent(JSON.stringify(facetGroups));
      const params = new URLSearchParams({facets, limit:"15", index:q?"relevance":"downloads"});
      if(q) params.set("query", q);
      const url = `https://api.modrinth.com/v2/search?${params.toString()}`;
      const data = await fetch(url,{headers:{"Accept":"application/json"}}).then(r=>{if(!r.ok)throw new Error("HTTP "+r.status);return r.json();});
      $("#modsCount").textContent = `${data.hits.length} результатов`;
      $("#modsList").innerHTML = data.hits.map(x=>`<div class="modrinth-card"><img src="${escapeHtml(x.icon_url||"")}" onerror="this.style.visibility='hidden'"><div class="mod-copy"><b>${escapeHtml(x.title)}</b><p>${escapeHtml(x.description||"Без описания")}</p><small>${Number(x.downloads||0).toLocaleString("ru-RU")} загрузок · ${escapeHtml(x.author||"Автор")}</small></div><button class="btn" data-project="${escapeHtml(x.project_id)}">Установить</button></div>`).join("") || `<div class="empty-state">Ничего не найдено для этой версии.</div>`;
      $$("#modsList [data-project]").forEach(b=>b.onclick=async()=>{if(!api.install_modrinth)return toast("Недоступно","Установка доступна в установленном приложении.",true);b.disabled=true;b.textContent="…";const r=await api.install_modrinth(b.dataset.project,version);b.disabled=false;b.textContent="Установить";if(r.ok)toast("Мод установлен",r.name||"Modrinth");else toast("Не удалось установить",r.error||"Ошибка",true);});
    } catch(e) {
      $("#modsList").innerHTML = `<div class="empty-state">Не удалось подключиться к Modrinth. Проверь интернет и попробуй снова.</div>`;
      $("#modsCount").textContent = "Нет соединения";
    }
    return;
  }
  caption.textContent = "Компоненты текущей сборки";
  const items=[
    {name:"Fabric Loader",desc:"Загрузчик модификаций для Minecraft 1.21.4",kind:"core",state:"Установлен",ok:true,version:"0.16.10"},
    {name:"Fabric API",desc:"Базовые API и события для совместимых модов",kind:"core",state:S.installed.fabricapi?"Установлен":"Будет установлен",ok:!!S.installed.fabricapi,version:S.fabric_api||"0.119.2"},
    {name:"Borsh Visual",desc:"Косметика, визуальные эффекты, HUD и меню клиента",kind:"visual",state:S.mod_found?"Установлен":"Не найден",ok:!!S.mod_found,version:S.mod_version||"1.5.0"},
    {name:"Borsh Launcher Bridge",desc:"Связь лаунчера с локальными настройками и профилем",kind:"visual",state:"В комплекте",ok:true,version:"1.0"}
  ];
  const q=($("#modSearch")?.value||"").trim().toLowerCase();
  const shown=items.filter(x=>(modFilter==="all"||x.kind===modFilter)&&(!q||(x.name+" "+x.desc).toLowerCase().includes(q)));
  $("#modsCount").textContent=`${shown.length} компонентов`;
  $("#modsList").innerHTML=shown.map(x=>`<div class="mod-row"><div class="mod-icon ${x.kind}">${x.kind==="core"?"▦":"✦"}</div><div class="mod-copy"><b>${escapeHtml(x.name)}</b><p>${escapeHtml(x.desc)}</p><small>v${escapeHtml(x.version)}</small></div><span class="mod-state ${x.ok?"ok":"pending"}">${x.ok?"✓":"◷"} ${x.state}</span></div>`).join("")||`<div class="empty-state">Компоненты не найдены.</div>`;
}

function renderInstances(){
  $("#instancePlaytime").textContent=fmtTime(S.playtime||0);
  $("#instanceModsCount").textContent=String((S.installed?.fabricapi?3:2)+(S.mod_found?1:0));
}
function assistantMessage(kind, title, body, extra=""){
  const el=document.createElement("div");el.className="assistant-message "+kind;
  el.innerHTML=`<b>${escapeHtml(title)}</b><p>${escapeHtml(body)}</p>${extra}`;
  $("#assistantMessages").appendChild(el);el.scrollIntoView({block:"end",behavior:"smooth"});
}
function diagnoseLog(raw){
  const t=String(raw||"").toLowerCase();
  const findings=[];
  const add=(name,detail,fix)=>findings.push({name,detail,fix});
  if(/failed to load required shader programs|shader compilation|shader.*failed/.test(t))
    add("Ошибка шейдеров","Один из шейдерпаков или его ресурсы не загрузились.","Отключи шейдерпак и проверь его совместимость с Minecraft 1.21.4 и Iris. Если ошибка указывает на конкретный мод — временно отключи именно его.");
  if(/mixin apply failed|could not find any targets|critical injection failure/.test(t))
    add("Конфликт Mixin","Мод не смог применить внедрение к нужному классу Minecraft.","Проверь версии мода, Fabric Loader и Minecraft. Обнови или временно убери мод, указанный рядом с первой ошибкой Mixin.");
  if(/outofmemoryerror|java heap space|gc overhead limit exceeded/.test(t))
    add("Не хватает памяти Java","Лог содержит ошибку нехватки памяти.","Закрой тяжёлые приложения и выставь 4–6 ГБ RAM для небольшой сборки. Не выделяй больше примерно половины доступной оперативной памяти.");
  if(/modresolutionexception|incompatible mod set|depends on.*but|requires.*version/.test(t))
    add("Несовместимые моды","Обнаружена проблема зависимостей или версий модов.","Сверь версии каждого мода с Minecraft 1.21.4 и Fabric. Установи недостающие зависимости или убери несовместимый мод.");
  if(/unsupportedclassversionerror|class file version/.test(t))
    add("Неподходящая Java","Класс собран для другой версии Java.","Для Minecraft 1.21.4 используй Java 21 x64.");
  if(/exit code -1073741819|access violation|0xc0000005/.test(t))
    add("Сбой нативного компонента или драйвера","В логе есть признаки аварийного завершения процесса.","Обнови драйвер видеокарты, отключи оверлеи и проверь запуск без шейдеров и сторонних модов.");
  if(!findings.length){
    if(!raw.trim())return "Лог пустой. Вставь текст latest.log или crash-report.";
    return "Я не нашёл знакомую сигнатуру ошибки. Пришли полный crash-report, особенно строки начиная с первой ERROR/Exception и блок Caused by. Не удаляй верхнюю часть лога.";
  }
  return findings.map((f,i)=>`${i+1}. ${f.name}\n${f.detail}\nЧто попробовать: ${f.fix}`).join("\n\n");
}
function sendAssistant(){
  const raw=$("#assistantInput").value.trim();if(!raw)return toast("Добавь описание или лог","Поле пока пустое.",true);
  assistantMessage("user","Ты",raw.length>1300?raw.slice(0,1300)+"…":raw);
  const answer=diagnoseLog(raw);
  assistantMessage("bot","Результат диагностики",answer);
  $("#assistantInput").value="";
}

function renderHomeFriends() {
  const l = $("#hfList"); if (!l) return;
  $("#hfCount").textContent = friends.length + " в списке";
  l.innerHTML = friends.length ? friends.slice(0, 3).map(n => `<div class="hf-row"><span>${escapeHtml(n.charAt(0).toUpperCase())}</span><b>${escapeHtml(n)}</b></div>`).join("") : `<div class="hf-empty">Здесь появятся твои друзья из Borsh</div>`;
  const o = $("#hfOpen"); if (o) o.onclick = () => setView("friends");
}
function renderFriends() {
  renderHomeFriends();
  const list = $("#friendList");
  const count = friends.length;
  $("#friendCount").textContent = `${count} ${count === 1 ? "друг" : count >= 2 && count <= 4 ? "друга" : "друзей"}`;
  if($("#friendLocalCount"))$("#friendLocalCount").textContent=String(count);
  if($("#friendTabCount"))$("#friendTabCount").textContent=String(count);
  if (!count) {
    list.innerHTML = `<div class="friends-empty"><div class="empty-icon">✦</div><b>Пока нет друзей</b><span>Добавь друга по персональному коду Borsh.</span></div>`;
    return;
  }
  list.innerHTML = friends.map(name => `
    <div class="friend-row">
      <div class="friend-avatar">${escapeHtml(name.charAt(0).toUpperCase())}</div>
      <div class="friend-details"><b>${escapeHtml(name)}</b><span>Друг Borsh Visual</span></div>
      <button class="friend-remove" data-nick="${escapeHtml(name)}" title="Удалить из друзей">Убрать</button>
    </div>`).join("");
  $$(".friend-remove", list).forEach(button => button.onclick = async () => {
    const name = button.dataset.nick;
    const result = await api.remove_friend(name);
    if (!result.ok) return toast("Не удалось удалить", result.error || "", true);
    friends = result.friends || friends.filter(n => n.toLowerCase() !== name.toLowerCase());
    renderFriends(); toast("Друг удалён", name);
  });
}

let friends = [];
async function refreshFriends() {
  if (!api || typeof api.friends !== "function") return;
  const codeResult=api.friend_code?await api.friend_code():{ok:false};
  const codeEl=$("#friendCodeValue");
  if(codeEl)codeEl.textContent=codeResult.ok?codeResult.code:"Сначала войди в аккаунт Borsh";
  const result = await api.friends();
  if (!result.ok) return toast("Список друзей недоступен", result.error || "", true);
  friends = Array.isArray(result.friends) ? result.friends : [];
  renderFriends();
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
  const r = await api.status(); S.installed = r.installed; S.mod_found = r.mod_found !== false;
  for (const key of ["mod_version", "installed_mod_version", "mod_needs_update", "mod_duplicate_files", "mod_renderer_duplicate_files", "mod_sha256"]) if (key in r) S[key] = r[key];
  renderCards();
}

/* ───────── старт ───────── */
let lastMediaKey = "", lastLyricsSearchKey = "", currentMedia = null;
function mediaToast(title, message, error=false){ if(typeof toast==="function")toast(title,message,error); }
function cleanMediaTitle(value){
  return String(value||"")
    .replace(/\s*[\[(](?:official\s+)?(?:music\s+)?(?:video|audio|lyrics?|visuali[sz]er)[^\])]*[\])]/gi," ")
    .replace(/\s*[|·–—-]\s*(?:official\s+)?(?:music\s+)?(?:video|audio|lyrics?|visuali[sz]er)\b.*$/i," ")
    .replace(/\s+/g," ").trim();
}
function mediaTitleMatches(candidate,expected){
  const norm=v=>cleanMediaTitle(v).toLowerCase().replace(/[^a-zа-я0-9]+/gi,"").trim();
  const a=norm(candidate), b=norm(expected);
  if(!a||!b)return false;
  if(a===b)return true;
  return String(expected||"").split(/\s+[|·–—-]\s+/).some(part=>norm(part)===a);
}
function renderMediaStatus(data){
  currentMedia=data||{};
  const active=!!(data&&data.playing&&data.title);
  const live=$("#musicLive"), title=$("#musicNowTitle"), artist=$("#musicNowArtist"), cover=$("#musicCover"), progress=$("#musicProgress");
  if(live){live.classList.toggle("active",active);live.innerHTML=`<i></i> ${active?"MEDIA SESSION ACTIVE":"ОЖИДАНИЕ МЕДИА"}`;}
  if(title)title.textContent=active?data.title:"Нет активного трека";
  if(artist)artist.textContent=active?[data.artist,data.album,data.source].filter(Boolean).join(" · "):"Открой YouTube, Spotify или SoundCloud и запусти видео/музыку.";
  if(cover){const src=data&&data.cover_data?`data:image/png;base64,${data.cover_data}`:"";if(cover.src!==src)cover.src=src;}
  if(progress){const pct=active&&Number(data.duration_seconds)>0?Math.max(0,Math.min(100,Number(data.position_seconds)/Number(data.duration_seconds)*100)):0;progress.style.width=pct+"%";}
  const key=active?`${data.title}|${data.artist}`:"";
  if(key && key!==lastMediaKey){lastMediaKey=key;if(key!==lastLyricsSearchKey){lastLyricsSearchKey=key;searchSyncedLyrics(`${cleanMediaTitle(data.title)} ${data.artist||""}`,true,data.title,data.artist);}}
  if(!active)lastMediaKey="";
}
async function refreshMusic(){
  try{const data=api&&api.get_media_status?await api.get_media_status():null;renderMediaStatus(data||{});}
  catch(e){renderMediaStatus({});}
}
function renderLyricsResults(results){
  const host=$("#musicLyricsResults");if(!host)return;
  if(!Array.isArray(results)||!results.length){host.innerHTML='<div class="music-empty">Синхронизированный текст не найден. Попробуй другое название или исполнителя.</div>';return;}
  host.innerHTML=results.map((r,i)=>`<article class="music-result"><div class="music-result-copy"><b>${escapeHtml(r.track||"Без названия")}</b><small>${escapeHtml([r.artist,r.album,r.has_synced?"Есть таймкоды":"Только обычный текст"].filter(Boolean).join(" · "))}</small></div><button class="btn ${r.has_synced?"primary":""}" data-lyrics-index="${i}" ${r.has_synced?"":"disabled"}>${r.has_synced?"В HUD":"Нет тайминга"}</button></article>`).join("");
  $$('[data-lyrics-index]',host).forEach(button=>button.onclick=async()=>{
    const r=results[Number(button.dataset.lyricsIndex)];if(!r||!r.has_synced)return;
    button.disabled=true;const saved=await api.save_synced_lyrics(r.track,r.artist,r.synced_lyrics);
    if(saved&&saved.ok)mediaToast("Текст добавлен",`${r.track} — синхронизация появится под верхним HUD в Minecraft.`);
    else mediaToast("Не удалось сохранить",saved?.error||"Ошибка записи",true);
    button.disabled=false;
  });
}
async function searchSyncedLyrics(query,auto=false,track="",artist=""){
  const host=$("#musicLyricsResults");if(!query.trim())return;
  if(host&&!auto)host.innerHTML='<div class="music-empty">Ищу синхронизированные строки…</div>';
  try{
    const found=await api.search_synced_lyrics(query);
    if(!found||!found.ok){if(!auto)mediaToast("Поиск текста",found?.error||"Сервис недоступен",true);return;}
    const results=found.results||[];
    if(auto){
      const norm=v=>cleanMediaTitle(v).toLowerCase().replace(/[^a-zа-я0-9]+/gi,"").trim();
      const exact=results.find(r=>r.has_synced&&mediaTitleMatches(r.track,track)&&(!artist||norm(r.artist)===norm(artist)));
      const titleOnly=exact||results.find(r=>r.has_synced&&mediaTitleMatches(r.track,track));
      if(titleOnly){const saved=await api.save_synced_lyrics(titleOnly.track,titleOnly.artist,titleOnly.synced_lyrics);if(saved?.ok)mediaToast("Текст синхронизирован",`${titleOnly.track} добавлен в HUD Minecraft.`);}
      if(host&&document.querySelector('[data-view="music"].active'))renderLyricsResults(results);
    }else renderLyricsResults(results);
  }catch(e){if(!auto)mediaToast("Ошибка поиска",String(e).slice(0,140),true);}
}
async function openMusicSearch(provider){
  const query=$("#musicQuery")?.value.trim();if(!query)return mediaToast("Поиск музыки","Введи название песни или видео.",true);
  const r=await api.search_music(provider,query);if(!r?.ok)mediaToast("Не удалось открыть поиск",r?.error||"",true);
}

async function start(a) {
  api = a; paintIcons();
  S = await api.init();
  const gate=$("#accountGate");
  const openAccountGate = async () => {
    const auth = await api.account_status();
    S.account_status = auth;
    if (auth && auth.authenticated) {
      renderAccount();
      setView("accounts");
      return;
    }
    const server = api.auth_server_url ? await api.auth_server_url() : {url:""};
    const site = api.account_website_url ? await api.account_website_url() : {url:""};
    const serverField=$("#gateServerUrl"), siteField=$("#gateSiteUrl");
    if(serverField && document.activeElement!==serverField) serverField.value=server.url||"";
    if(siteField && document.activeElement!==siteField) siteField.value=site.url||"";
    $("#gateError").textContent = auth && auth.error ? auth.error : "";
    gate.hidden=false;
    requestAnimationFrame(()=>$("#gateAccountName").focus());
  };
  const closeAccountGate = () => { gate.hidden=true; $("#gateError").textContent=""; };
  const saveGateConnection = async () => {
    const serverUrl=$("#gateServerUrl").value.trim();
    const siteUrl=$("#gateSiteUrl").value.trim();
    if(serverUrl){
      const saved=await api.set_auth_server_url(serverUrl);
      if(!saved || !saved.ok) throw new Error(saved?.error||"Не удалось сохранить сервер аккаунтов.");
    }
    if(api.set_account_website_url){
      const savedSite=await api.set_account_website_url(siteUrl);
      if(!savedSite || !savedSite.ok) throw new Error(savedSite?.error||"Не удалось сохранить сайт аккаунтов.");
    }
    return true;
  };
  $("#gateClose").onclick=closeAccountGate;
  $("#gateSaveConnection").onclick=async()=>{
    const b=$("#gateSaveConnection"); b.disabled=true;
    try{await saveGateConnection(); $("#gateError").textContent="Адреса сохранены.";}
    catch(e){$("#gateError").textContent=e.message||"Не удалось сохранить настройки.";}
    finally{b.disabled=false;}
  };
  $("#gateWebsiteBtn").onclick=async()=>{
    const result=await api.open_account_website();
    if(!result || !result.ok) toast("Сайт аккаунтов",result?.error||"Сайт ещё не настроен.",true);
  };
  const submitGate=async()=>{
    const username=$("#gateAccountName").value.trim(), password=$("#gatePassword").value;
    const button=$("#gateLogin");
    $("#gateError").textContent="";button.disabled=true;button.textContent="Входим…";
    try{
      if($("#gateServerUrl").value.trim() || $("#gateSiteUrl").value.trim()) await saveGateConnection();
      const result=await api.login_account(username,password);
      if(!result || !result.ok) throw new Error(result?.error||"Не удалось войти в аккаунт.");
      $("#gatePassword").value="";gate.hidden=true;
      S=await api.init();
      $("#mcDir").textContent=S.mc_dir+(S.mc_found?"":"  (будет создана)");$("#instDir").textContent=S.inst_dir;
      renderAccount();await renderProfile();await refreshFriends();
      toast("Вход выполнен",`Добро пожаловать, ${result.username||username}.`);
    }catch(error){$("#gateError").textContent=error.message||"Ошибка подключения к серверу аккаунтов.";}
    finally{button.disabled=false;button.textContent="Войти и продолжить";}
  };
  $("#gateLogin").onclick=submitGate;
  ["#gatePassword","#gateAccountName"].forEach(sel=>$(sel)?.addEventListener("keydown",e=>{if(e.key==="Enter")submitGate();}));
  // The main launcher remains visible at startup. Authentication is mandatory only for playing.
  if(S.account_status && S.account_status.authenticated){
    S.account_status = await api.account_status();
  }
  $("#accountBtn").onclick=openAccountGate;
  // Keep the gate closed on startup; the Play action will request sign-in when needed.
  $("#ver").textContent = S.version;
  $("#mcDir").textContent = S.mc_dir + (S.mc_found ? "" : "  (будет создана)");
  $("#instDir").textContent = S.inst_dir;
  $("#ram").value = S.ram; $("#ramVal").textContent = S.ram;
  S.mod_found = S.mod_found !== false;

  BorshViewer.init($("#skinCanvas"), $("#stage").clientWidth || 600, $("#stage").clientHeight || 400);
  // Defensive client-side migration: display exactly one saved wearable even if
  // a pre-single-slot account/config had several values set at the same time.
  if (Number(S.model_cosmetic||0)>0) { S.pet=0; S.cosmetic=0; await api.set_pet(0); await api.set_cosmetic(0); }
  else if (Number(S.cosmetic||0)>0 && Number(S.pet||0)>0) { S.pet=0; await api.set_pet(0); }
  await applySkin(S.skin, S.model);
  BorshViewer.setWings(-1);
  BorshViewer.setPet(S.pet);
  new ResizeObserver(fitCanvas).observe($("#stage")); fitCanvas();

  renderAccount(); renderPets(); renderHomeFriends(); try{refreshFriends()}catch(e){} renderCosmetics(); renderKillEffects(); renderCards(); renderCatalog(); renderProfile();

  $("#animChips").innerHTML = ANIMS.map(([k, n], i) => `<button class="achip${i ? "" : " sel"}" data-a="${k}">${n}</button>`).join("");
  $$("#animChips .achip").forEach(b => b.onclick = () => {
    $$("#animChips .achip").forEach(x => x.classList.toggle("sel", x === b)); BorshViewer.setAnim(b.dataset.a);
  });
  $("#spin").onchange = e => BorshViewer.setSpin(e.target.checked);

  $$(".nav[data-view]").forEach(b => b.onclick = () => setView(b.dataset.view));
  $("#musicSearchYoutube").onclick=()=>openMusicSearch("youtube");
  $("#musicSearchSpotify").onclick=()=>openMusicSearch("spotify");
  $("#musicSearchSoundcloud").onclick=()=>openMusicSearch("soundcloud");
  $("#musicQuery").onkeydown=e=>{if(e.key==="Enter")openMusicSearch("youtube");};
  $("#musicFindLyrics").onclick=()=>{const q=$("#musicQuery").value.trim()||[currentMedia?.title,currentMedia?.artist].filter(Boolean).join(" ");searchSyncedLyrics(q,false);};
  $("#musicRefresh").onclick=refreshMusic;
  setInterval(()=>refreshMusic(),3000);
  $$("[data-friend-tab]").forEach(b=>b.onclick=()=>{
    $$("[data-friend-tab]").forEach(x=>x.classList.toggle("active",x===b));
    const mode=b.dataset.friendTab;
    if(mode==="friends") return renderFriends();
    const title=mode==="incoming"?"Входящие заявки":"Отправленные заявки";
    $("#friendList").innerHTML=`<div class="friends-empty"><div class="empty-icon">✦</div><b>${title}</b><span>Для взаимного добавления обменяйтесь кодами Borsh и добавьте друг друга.</span></div>`;
  });
  $("#cosmeticSearch").oninput = renderCatalog; $("#cosmeticSort").onchange = renderCatalog;
  $$("#cosmeticFilters .filter-pill").forEach(b=>b.onclick=()=>{catalogFilter=b.dataset.filter;$$("#cosmeticFilters .filter-pill").forEach(x=>x.classList.toggle("active",x===b));renderCatalog();});
  $("#modSearch").oninput = () => { if(modsSource==="local")renderMods(); else { clearTimeout(window.__modSearchTimer);window.__modSearchTimer=setTimeout(renderMods,350); } };
  $$(".source-tab").forEach(b=>b.onclick=()=>{$$(".source-tab").forEach(x=>x.classList.toggle("active",x===b));modsSource=b.dataset.source;renderMods();});
  $("#modGameVersion").onchange=()=>{if(modsSource!=="local")renderMods();};
  $("#instancePlay").onclick=()=>$("#playBtn").click();
  $("#btnOpenVersions").onclick=()=>api.open_folder();
  $("#btnNewInstance").onclick=()=>toast("Создание сборок","Пока доступна основная сборка Borsh Visual 1.21.4.");
  $("#instanceVanilla").onclick=()=>toast("Профиль Vanilla","Независимый запуск Vanilla будет добавлен отдельно; текущая кнопка запускает Borsh Visual.");
  $("#instanceMore").onclick=()=>toast("Borsh Visual 1.21.4","Текущая основная сборка.");
  $("#instanceSearch").oninput=e=>{$("#instanceGrid").style.opacity=e.target.value.trim()&&!/borsh|visual|1\.21\.4/i.test(e.target.value)?"0.35":"1";};
  $("#btnImportBuild").onclick=()=>toast("Импорт сборки","Импорт .mrpack пока не подключён.");
  $("#btnNewInstanceEmpty").onclick=()=>$("#btnNewInstance").click();
  $("#instanceFabricPlay").onclick=()=>$("#playBtn").click();
  $("#accountCosmeticsBtn").onclick=()=>setView("cosmetics");
  $$("[data-game-version]").forEach(b=>b.onclick=()=>{$$("[data-game-version]").forEach(x=>x.classList.toggle("active",x===b));$("#modGameVersion").value=b.dataset.gameVersion;$("#modGameVersion").dispatchEvent(new Event("change"));});
  $("#assistantSend").onclick=sendAssistant;
  $("#assistantInput").onkeydown=e=>{if(e.key==="Enter"&&!e.shiftKey){e.preventDefault();sendAssistant();}};
  $("#assistantClear").onclick=()=>{$("#assistantMessages").innerHTML="";$("#assistantInput").value="";};
  $("#assistantNew").onclick=()=>{$("#assistantMessages").innerHTML="";assistantMessage("bot","Новый чат","Опиши проблему или вставь лог вылета Minecraft.");};
  $("#assistantCrashQuick").onclick=()=>{setView("assistant");$("#assistantInput").focus();toast("Вставь лог","Автоматическое чтение последнего лога пока не подключено.");};
  $$("#modFilters .filter-pill").forEach(b=>b.onclick=()=>{modFilter=b.dataset.filter;$$("#modFilters .filter-pill").forEach(x=>x.classList.toggle("active",x===b));renderMods();});
  $("#profileNickSave").onclick=async()=>{const r=await api.set_nick($("#profileNickInput").value.trim());if(!r.ok)return toast("Ник не сохранён",r.error||"",true);S.nick=r.nick;renderAccount();await renderProfile();toast("Ник сохранён",`${r.nick}. Полностью перезапусти Minecraft, чтобы новый ник появился в игре.`);};
  $("#profileNickInput").onkeydown=e=>{if(e.key==="Enter")$("#profileNickSave").click();};
  $("#addProfileBtn").onclick=async()=>{const n=$("#newProfileNick").value.trim();if(!n)return toast("Введи ник","",true);const r=await api.add_profile(n);if(!r.ok)return toast("Не удалось добавить",r.error||"",true);$("#newProfileNick").value="";await renderProfile();toast("Профиль добавлен",n);};
  $("#newProfileNick").onkeydown=e=>{if(e.key==="Enter")$("#addProfileBtn").click();};
  $("#accountInfoBtn").onclick=()=>toast("Microsoft OAuth","Нужен Client ID своего приложения Microsoft Entra. Новый OAuth-клиент может требовать отдельного разрешения Minecraft API.");
  $("#saveMicrosoftClientId").onclick=async()=>{const r=await api.set_microsoft_client_id($("#microsoftClientId").value.trim());if(!r.ok)return toast("Client ID не сохранён",r.error||"",true);await renderProfile();toast("Client ID сохранён","Теперь можно войти через Microsoft.");};
  $("#loginMicrosoftBtn").onclick=async()=>{toast("Вход Microsoft","Откроется официальный браузер Microsoft. Не вводи пароль в Borsh Launcher.");const r=await api.login_microsoft();if(!r.ok)return toast("Не удалось войти",r.error||"",true);S.nick=r.nick;renderAccount();await renderProfile();toast("Microsoft подключён",`${r.nick}. При следующем запуске Minecraft будет использован online-токен.`);};
  $("#logoutMicrosoftBtn").onclick=async()=>{const r=await api.logout_microsoft();if(!r.ok)return toast("Не удалось выйти",r.error||"",true);S.nick=r.nick;renderAccount();await renderProfile();toast("Выход выполнен","Теперь выбран локальный offline-профиль.");};
  $("#tagGear").onclick = () => setView("accounts");
  // accountBtn is wired above to the login/account gate; do not overwrite it here.
  $("#btnMin").onclick = () => api.minimize(); $("#btnClose").onclick = () => api.close();
  ["#btnFolder", "#btnFolder2", "#btnFolder3"].forEach(s => $(s).onclick = () => api.open_folder());

  $("#btnNickSave").onclick = async () => {
    const r = await api.set_nick($("#nickInput").value.trim());
    if (!r.ok) return toast("Ник не сохранён", r.error, true);
    S.nick = r.nick; renderAccount(); await renderProfile();
    toast("Ник сохранён", `${r.nick}. Полностью перезапусти Minecraft, чтобы новый ник появился в игре.`);
  };
  $("#nickInput").onkeydown = e => { if (e.key === "Enter") $("#btnNickSave").click(); };
  const addFriend = async () => {
    const field = $("#friendNick"), nick = field.value.trim();
    if (!nick) return toast("Введи код друга Borsh", "", true);
    const result = await api.add_friend(nick);
    if (!result.ok) return toast("Не удалось добавить", result.error || "", true);
    friends = result.friends || friends;
    field.value = "";
    renderFriends(); toast("Друг добавлен", result.added_nick || nick);
  };
  $("#btnFriendAdd").onclick = addFriend;
  $("#friendNick").onkeydown = e => { if (e.key === "Enter") addFriend(); };
  $("#btnFriendsRefresh").onclick = refreshFriends;
  const copyBorshCode=async()=>{const r=api.friend_code?await api.friend_code():{ok:false};if(!r.ok)return toast("Код недоступен",r.error||"Войди в аккаунт",true);try{await navigator.clipboard.writeText(r.code);toast("Код скопирован",r.code);}catch(e){const t=document.createElement("textarea");t.value=r.code;document.body.appendChild(t);t.select();const ok=document.execCommand("copy");t.remove();toast(ok?"Код скопирован":"Не удалось скопировать",ok?r.code:"Скопируй код вручную.",!ok);}};
  $("#btnFriendCodeCopy").onclick=copyBorshCode;
  $("#borshCopyCode").onclick=copyBorshCode;
  $("#borshLogout").onclick=async()=>{const r=await api.logout_account();if(!r.ok)return toast("Не удалось выйти",r.error||"",true);S=await api.init();renderAccount();await renderProfile();toast("Выход выполнен","Для следующего запуска потребуется снова войти в Borsh.");};
  $("#accountChangePassword").onclick=async()=>{const current=$("#accountCurrentPassword").value,newPassword=$("#accountNewPassword").value;const r=await api.change_account_password(current,newPassword);if(!r.ok)return toast("Не удалось сменить пароль",r.error||"",true);$("#accountCurrentPassword").value="";$("#accountNewPassword").value="";toast("Пароль обновлён","Новый хэш сохранён локально.");};
  $$(".friend-tab").forEach(b=>b.onclick=()=>{$$(".friend-tab").forEach(x=>x.classList.toggle("active",x===b));if(b.dataset.friendTab==="friends"){renderFriends();}else{$("#friendList").innerHTML=`<div class="friends-empty"><div class="empty-icon">✦</div><b>${b.dataset.friendTab==="incoming"?"Входящих заявок нет":"Отправленных заявок нет"}</b><span>Заявки пока не доставляются через сервер. Обменяйтесь кодами Borsh напрямую.</span></div>`;}});
  $("#killSelect").onclick = async () => {
    const next = S.kill_effect === "SHAHED" ? "" : "SHAHED";
    await api.set_kill_effect(next); S.kill_effect = next; renderKillEffects();
    toast(next ? "Kill Effect включён" : "Kill Effect выключен", next || "Без эффекта");
  };
  $("#killPreview").onclick = async () => {
    const result = await api.preview_kill_effect();
    if (result && result.ok === false) toast("Предпросмотр недоступен", result.error || "", true);
    else toast("Предпросмотр отправлен", "Открой Minecraft с Borsh Visual.");
  };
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
    if (r.ok && r.nick) { S.nick = r.nick; renderAccount(); await renderProfile(); toast("Профиль обновлён", `${r.nick}. Новый ник применяется после перезапуска Minecraft.`); }
  };
  $("#skinNick").onkeydown = e => { if (e.key === "Enter") $("#btnSkinNick").click(); };
  $("#btnSkinReset").onclick = async () => skinResult(await api.reset_skin(), "Стандартный скин");

  $("#playBtn").onclick = async () => {
    if (busy) return;
    const authStatus = await api.account_status();
    S.account_status = authStatus;
    if (!authStatus || !authStatus.authenticated) {
      renderAccount();
      await openAccountGate();
      toast("Нужен аккаунт Borsh", "Войди в аккаунт, чтобы запустить игру.", true);
      return;
    }
    renderAccount();
    busy = true; setPlay("busy", "Подготовка…", 2);
    const r = await api.launch();
    if (!r.ok) { busy = false; setPlay("idle"); toast("Не удалось запустить", r.error || "", true); }
  };
  refreshStatus();
  setTimeout(() => $("#bootSplash")?.classList.add("hide"), 1050);
}

window.addEventListener("pywebviewready", () => { if (!started) { started = true; start(window.pywebview.api); } });
setTimeout(() => { if (!started && !window.pywebview) { started = true; start(mock); } }, 350);
