'use strict';
/* Página "Servidor": escolhe a que servidor o jogo se conecta. */
(function () {
  const api = window.jwarDesktop;
  const $ = (id) => document.getElementById(id);

  function showProblem(message) {
    $('problem').textContent = message || '';
    $('problem').hidden = !message;
  }

  api.server.info().then((info) => {
    $('url').value = info.current || info.suggested || '';
    $('url').select();
    $('back').hidden = !info.current;
    showProblem(info.problem);
  });

  $('form').addEventListener('submit', async (event) => {
    event.preventDefault();
    showProblem('');
    $('connect').disabled = true;
    $('connect').textContent = 'Conectando…';
    const result = await api.server.connect($('url').value);
    if (result?.ok) return;
    $('connect').disabled = false;
    $('connect').textContent = 'Conectar';
    showProblem(result?.message || 'Não consegui conectar.');
  });
  $('host').addEventListener('click', () => api.server.openHostPage());
  $('back').addEventListener('click', () => api.backToGame());
})();
