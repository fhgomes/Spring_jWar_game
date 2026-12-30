'use strict';
/* Página "Hospedar nesta máquina" — fala com o processo principal via window.jwarDesktop. */
(function () {
  const api = window.jwarDesktop;
  const $ = (id) => document.getElementById(id);
  const views = ['idle', 'starting', 'ready', 'problem'];

  function show(name) {
    for (const v of views) $(`view-${v}`).hidden = v !== name;
  }

  function addressItem(url, note) {
    const li = document.createElement('li');
    const code = document.createElement('code');
    code.textContent = url;
    if (note) {
      const small = document.createElement('small');
      small.textContent = note;
      const wrap = document.createElement('div');
      wrap.append(code, small);
      li.append(wrap);
    } else {
      li.append(code);
    }
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'small';
    btn.textContent = 'Copiar';
    btn.addEventListener('click', async () => {
      await api.copyText(url);
      btn.textContent = 'Copiado!';
      setTimeout(() => (btn.textContent = 'Copiar'), 1500);
    });
    li.append(btn);
    return li;
  }

  function render(status) {
    if (!status) return;
    const log = (status.log || []).join('\n');
    switch (status.state) {
      case 'checking':
      case 'starting': {
        show('starting');
        $('log').textContent = log;
        if (status.startedAt) {
          const secs = Math.max(0, Math.round((Date.now() - status.startedAt) / 1000));
          $('starting-text').textContent = `Subindo o servidor na porta ${status.port}… (${secs}s) Isso costuma levar cerca de um minuto.`;
        }
        break;
      }
      case 'ready': {
        show('ready');
        $('local-url').textContent = status.url;
        const lan = $('lan');
        lan.replaceChildren();
        if (status.lan && status.lan.length) {
          const detail = status.lanDetail || status.lan.map((url) => ({ url, name: '', main: true }));
          detail.forEach((a) => lan.append(addressItem(a.url, a.main ? a.name : `${a.name} — rede virtual/VPN, provavelmente não é este`)));
          $('lan-hint').hidden = false;
        } else {
          const li = document.createElement('li');
          li.textContent = 'Nenhuma rede encontrada: este computador não parece estar conectado a uma rede local.';
          lan.append(li);
          $('lan-hint').hidden = true;
        }
        $('btn-play').dataset.url = status.url;
        break;
      }
      case 'missing': {
        show('problem');
        $('problem-title').textContent = 'Falta alguma coisa para hospedar nesta máquina:';
        const list = $('problems');
        list.replaceChildren();
        for (const p of status.problems || []) {
          const li = document.createElement('li');
          li.dataset.code = p.code;
          const strong = document.createElement('strong');
          strong.textContent = p.title;
          const span = document.createElement('span');
          span.textContent = p.detail;
          li.append(strong, span);
          list.append(li);
        }
        $('problem-log').hidden = true;
        break;
      }
      case 'failed': {
        show('problem');
        $('problem-title').textContent = status.message || 'O servidor não subiu.';
        $('problems').replaceChildren();
        $('problem-log').hidden = !log;
        $('problem-log').textContent = log;
        break;
      }
      default:
        show('idle');
    }
  }

  let busy = false;
  async function start() {
    if (busy) return;
    busy = true;
    show('starting');
    try {
      render(await api.host.start());
    } finally {
      busy = false;
    }
  }

  $('btn-start').addEventListener('click', start);
  $('btn-retry').addEventListener('click', start);
  $('btn-cancel').addEventListener('click', async () => render(await api.host.stop()));
  $('btn-stop').addEventListener('click', async () => render(await api.host.stop()));
  $('btn-play').addEventListener('click', () => api.playOn($('btn-play').dataset.url));
  document.querySelectorAll('[data-back]').forEach((b) => b.addEventListener('click', () => api.backToGame()));

  api.host.onStatus(render);
  api.host.status().then(render);
  setInterval(async () => {
    if (!$('view-starting').hidden) render(await api.host.status());
  }, 1000);
})();
