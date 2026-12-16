(() => {
  const cfg = window.BORSH_CONFIG || {};
  const apiBase = String(cfg.API_BASE_URL || '').replace(/\/+$/, '');
  const funpayUrl = String(cfg.FUNPAY_URL || '').trim();
  const $ = (id) => document.getElementById(id);
  const panel = $('accountPanel'), dashboard = $('dashboard'), status = $('accountStatus'), dashboardStatus = $('dashboardStatus');
  const loginForm = $('loginForm'), registerForm = $('registerForm');
  const storageKey = 'borshvisual.account.token';
  let token = localStorage.getItem(storageKey) || '';
  let currentUser = null;

  const setStatus = (message, kind = '') => { for (const node of [status, dashboardStatus]) { if (!node) continue; node.textContent = message || ''; node.className = 'status-message' + (kind ? ' ' + kind : ''); } };
  const api = async (path, options = {}) => {
    if (!apiBase || apiBase.includes('REPLACE-WITH-YOUR-WORKER')) throw new Error('Сайт ещё не настроен: укажи API_BASE_URL в config.js.');
    const headers = new Headers(options.headers || {});
    if (options.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
    if (token) headers.set('Authorization', 'Bearer ' + token);
    const response = await fetch(apiBase + path, { ...options, headers, cache: 'no-store' });
    const type = response.headers.get('content-type') || '';
    if (!response.ok) {
      let message = 'Ошибка запроса (' + response.status + ')';
      if (type.includes('application/json')) { const data = await response.json().catch(() => ({})); message = data.error || message; }
      throw new Error(message);
    }
    if (type.includes('application/json')) return response.json();
    return response;
  };
  const saveToken = (value) => { token = value || ''; if (token) localStorage.setItem(storageKey, token); else localStorage.removeItem(storageKey); };
  const showTab = (name) => {
    loginForm.classList.toggle('hidden', name !== 'login');
    registerForm.classList.toggle('hidden', name !== 'register');
    document.querySelectorAll('.account-tab').forEach(button => button.classList.toggle('active', button.dataset.tab === name));
    setStatus('');
  };
  const showAccount = () => { $('account').scrollIntoView({ behavior: 'smooth' }); };
  document.querySelectorAll('.account-tab').forEach(button => button.addEventListener('click', () => showTab(button.dataset.tab)));
  $('openAccountTop').addEventListener('click', showAccount);
  $('mobileMenu').addEventListener('click', () => document.querySelector('.nav-links').classList.toggle('open'));
  document.querySelectorAll('.nav-links a').forEach(a => a.addEventListener('click', () => document.querySelector('.nav-links').classList.remove('open')));

  const buy = $('funpayBuy');
  if (funpayUrl.startsWith('https://') && !funpayUrl.includes('PASTE_')) buy.href = funpayUrl;
  else {
    buy.href = '#buy';
    buy.addEventListener('click', (event) => { event.preventDefault(); alert('Ссылка на твою страницу FunPay ещё не добавлена. Заполни FUNPAY_URL в site/config.js.'); });
  }

  const renderDashboard = (data) => {
    currentUser = data.user;
    panel.classList.add('hidden'); dashboard.classList.remove('hidden');
    $('dashboardName').textContent = currentUser.username;
    $('friendCode').textContent = currentUser.friend_code || '—';
    const active = Boolean(data.license && data.license.active);
    $('licenseStatus').textContent = active ? 'АКТИВНА' : 'НЕТ ЛИЦЕНЗИИ';
    $('licenseStatus').style.color = active ? '#168652' : '#c3212b';
    $('licenseDescription').textContent = active ? 'Доступ к загрузке открыт' : 'Активируй ключ FunPay ниже';
    $('downloadDescription').textContent = active ? 'Твоя лицензия подтверждена. Лаунчер доступен для скачивания.' : 'Скачивание откроется после активации ключа.';
    $('downloadButton').disabled = !active;
    $('downloadCard').classList.toggle('hidden', !active);
    $('activateExisting').classList.toggle('hidden', active);
  };
  const refreshMe = async () => { const data = await api('/v1/me', { method: 'GET' }); if (!data.ok) throw new Error('Не удалось получить профиль'); renderDashboard(data); };
  loginForm.addEventListener('submit', async (event) => {
    event.preventDefault(); setStatus('Входим в аккаунт…');
    const form = new FormData(loginForm);
    try {
      const data = await api('/v1/login', { method: 'POST', body: JSON.stringify({ username: form.get('username'), password: form.get('password') }) });
      saveToken(data.access_token); await refreshMe(); loginForm.reset(); setStatus('Вход выполнен.', 'success');
    } catch (error) { setStatus(error.message, 'error'); }
  });
  registerForm.addEventListener('submit', async (event) => {
    event.preventDefault(); setStatus('Проверяем ключ и создаём аккаунт…');
    const form = new FormData(registerForm);
    try {
      const data = await api('/v1/register', { method: 'POST', body: JSON.stringify({ username: form.get('username'), password: form.get('password'), license_code: form.get('license_code') }) });
      saveToken(data.access_token); await refreshMe(); registerForm.reset(); setStatus('Аккаунт создан, ключ активирован!', 'success');
    } catch (error) { setStatus(error.message, 'error'); }
  });
  $('activateForm').addEventListener('submit', async (event) => {
    event.preventDefault(); const input = new FormData(event.currentTarget).get('license_code');
    try { setStatus('Активируем ключ…'); await api('/v1/activate', { method: 'POST', body: JSON.stringify({ license_code: input }) }); await refreshMe(); event.currentTarget.reset(); setStatus('Лицензия активирована!', 'success'); }
    catch (error) { setStatus(error.message, 'error'); }
  });
  $('logoutButton').addEventListener('click', async () => {
    try { await api('/v1/logout', { method: 'POST', body: '{}' }); } catch { /* local sign-out remains available */ }
    saveToken(''); currentUser = null; dashboard.classList.add('hidden'); panel.classList.remove('hidden'); showTab('login'); setStatus('Ты вышел из аккаунта.', 'success');
  });
  $('copyFriendCode').addEventListener('click', async () => {
    try { await navigator.clipboard.writeText($('friendCode').textContent); $('copyFriendCode').textContent = 'Скопировано ✓'; }
    catch { setStatus('Не удалось скопировать код. Выдели его вручную.', 'error'); }
  });
  $('downloadButton').addEventListener('click', () => {
    // Повторно проверяем локальное состояние перед переходом на внешний файл.
    if (!currentUser || $('licenseStatus').textContent !== 'АКТИВНА') {
      setStatus('Сначала войди в аккаунт и активируй лицензию.', 'error');
      return;
    }
    const downloadUrl = String(cfg.DOWNLOAD_URL || '').trim();
    if (!downloadUrl.startsWith('https://drive.google.com/file/d/')) {
      setStatus('Ссылка на Google Drive не настроена в config.js.', 'error');
      return;
    }
    window.location.assign(downloadUrl);
  });

  if (token) refreshMe().catch(() => { saveToken(''); panel.classList.remove('hidden'); dashboard.classList.add('hidden'); });
  showTab('login');
})();


// ── интерактив витрины и появление блоков при прокрутке ──
document.querySelectorAll('.sc-row').forEach(r => r.addEventListener('click', () => r.classList.toggle('on')));
(function () {
  const title = document.getElementById('heroPreviewTitle');
  const list = document.getElementById('heroPreviewList');
  const tabs = [...document.querySelectorAll('[data-hero-tab]')];
  if (!title || !list || !tabs.length) return;

  const previews = {
    visuals: {
      title: 'Визуалы',
      items: [['◎', 'Кастомный прицел', 'НАСТРОЙКА'], ['✦', 'Косметика 3D', 'ВИЗУАЛ'], ['◌', 'Эффекты ударов', 'ЭФФЕКТ'], ['☼', 'Атмосфера мира', 'ОКРУЖЕНИЕ']],
    },
    hud: {
      title: 'Интерфейс HUD',
      items: [['⌁', 'Панель FPS и ping', 'МОНИТОР'], ['◉', 'Эффекты зелий', 'СПИСОК'], ['⌖', 'Игроки рядом · Near', 'РАДИУС 300'], ['⠿', 'Позиции элементов HUD', 'РЕДАКТОР']],
    },
    tools: {
      title: 'Инструменты',
      items: [['⚡', 'Оптимизация FPS', 'ПРОФИЛЬ'], ['◇', 'Метки и навигация', 'МИР'], ['♬', 'Музыка и строки', 'МЕДИА'], ['⌘', 'Конфиги настроек', 'ПРОФИЛЬ']],
    },
  };

  const render = (key) => {
    const data = previews[key] || previews.visuals;
    title.textContent = data.title;
    list.replaceChildren();
    data.items.forEach(([icon, name, type], index) => {
      const row = document.createElement('div');
      row.className = 'hero-preview-row' + (index < 2 ? ' is-on' : '');
      row.setAttribute('role', 'switch');
      row.setAttribute('aria-checked', index < 2 ? 'true' : 'false');
      row.tabIndex = 0;
      const badge = document.createElement('span');
      badge.className = 'hero-preview-icon';
      badge.textContent = icon;
      const label = document.createElement('span');
      label.textContent = name;
      const caption = document.createElement('small');
      caption.textContent = type;
      const toggle = document.createElement('span');
      toggle.className = 'hero-toggle';
      toggle.setAttribute('aria-hidden', 'true');
      const flip = () => {
        const active = row.classList.toggle('is-on');
        row.setAttribute('aria-checked', String(active));
      };
      row.addEventListener('click', flip);
      row.addEventListener('keydown', (event) => {
        if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); flip(); }
      });
      row.append(badge, label, caption, toggle);
      list.append(row);
    });
  };

  tabs.forEach((tab) => tab.addEventListener('click', () => {
    tabs.forEach((item) => {
      const active = item === tab;
      item.classList.toggle('active', active);
      item.setAttribute('aria-selected', String(active));
    });
    render(tab.dataset.heroTab);
  }));
  render('visuals');
})();
(function () {
  const items = document.querySelectorAll('.feature-card,.showcase-stage,.buy-card,.account-panel,.faq-list details,.cta');
  if (!('IntersectionObserver' in window)) return;
  items.forEach((el, i) => { el.classList.add('reveal'); el.style.setProperty('--d', (i % 3) * 80 + 'ms'); });
  const io = new IntersectionObserver(es => es.forEach(e => { if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); } }), { threshold: 0.12 });
  items.forEach(el => io.observe(el));
})();
