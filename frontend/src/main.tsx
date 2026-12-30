import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { QueryClientProvider } from '@tanstack/react-query';
import { App } from './App';
import { ToastViewport } from './components/ui/Toast';
import { ROUTER_BASENAME } from './lib/env';
import './lib/install';
import { queryClient } from './lib/queryClient';
import { initAuthListener, useAuthStore } from './stores/useAuthStore';
import './i18n';
import './styles/index.css';

// Server state belongs to one session: drop it whenever the session ends,
// whichever path ended it ("Sair", expired token, account deletion).
useAuthStore.subscribe((state, prev) => {
  if (prev.status === 'signed-in' && state.status !== 'signed-in') {
    queryClient.clear();
  }
});

initAuthListener();

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <QueryClientProvider client={queryClient}>
      <BrowserRouter basename={ROUTER_BASENAME}>
        <App />
        <ToastViewport />
      </BrowserRouter>
    </QueryClientProvider>
  </React.StrictMode>,
);
