'use strict';
/**
 * Preload (contextIsolation e sandbox ligados). A API `window.jwarDesktop` só existe nas páginas
 * do próprio app (app://jwar/__desktop/); a tela do jogo, que vem do servidor, não recebe nada.
 */
const { contextBridge, ipcRenderer } = require('electron');

if (window.location.protocol === 'app:') {
  contextBridge.exposeInMainWorld('jwarDesktop', {
    server: {
      info: () => ipcRenderer.invoke('jwar:server:info'),
      connect: (url) => ipcRenderer.invoke('jwar:server:connect', String(url)),
      openHostPage: () => ipcRenderer.invoke('jwar:server:host'),
    },
    host: {
      start: () => ipcRenderer.invoke('jwar:host:start'),
      stop: () => ipcRenderer.invoke('jwar:host:stop'),
      status: () => ipcRenderer.invoke('jwar:host:status'),
      onStatus: (callback) => {
        const listener = (_event, status) => callback(status);
        ipcRenderer.on('jwar:host:status', listener);
        return () => ipcRenderer.removeListener('jwar:host:status', listener);
      },
    },
    /** Abre o jogo em `url` (só aceita o servidor local hospedado por este app). */
    playOn: (url) => ipcRenderer.invoke('jwar:play-on', url),
    /** Volta para o jogo sem mudar de servidor. */
    backToGame: () => ipcRenderer.invoke('jwar:back'),
    copyText: (text) => ipcRenderer.invoke('jwar:copy', String(text)),
  });
}
