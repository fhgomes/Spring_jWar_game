import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

/** `VITE_BASE_PATH` normalised to "/", "/jwar/", ... (leading and trailing slash). */
function normalizeBase(raw: string | undefined): string {
  const trimmed = (raw ?? '').trim().replace(/^\/+|\/+$/g, '');
  return trimmed ? `/${trimmed}/` : '/';
}

// Vite config — see specs/007-ui-foundation FR-002, FR-020, FR-025
// and specs/013-dev-playable/contract.md §1 (auth mode) and §2 (base path).
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, __dirname, 'VITE_');
  const base = normalizeBase(env.VITE_BASE_PATH);
  // Where `vite dev` sends /api and /ws; set VITE_DEV_PROXY_TARGET to try the screen against another server.
  const proxyTarget = env.VITE_DEV_PROXY_TARGET || 'http://localhost:8080';
  // Another server only allows its own origin: without the header it treats the call as same-origin.
  const dropOrigin = env.VITE_DEV_PROXY_TARGET
    ? {
        configure: (proxy: {
          on(event: string, handler: (req: { removeHeader(name: string): void }) => void): void;
        }) => {
          proxy.on('proxyReq', (req) => req.removeHeader('origin'));
          proxy.on('proxyReqWs', (req) => req.removeHeader('origin'));
        },
      }
    : {};

  return {
    base,
    plugins: [react()],
    resolve: {
      alias: {
        '@': path.resolve(__dirname, './src'),
      },
    },
    server: {
      port: 5173,
      proxy: {
        // The gateway strips the prefix before the request reaches the server (contract §2).
        [`${base}api`]: {
          target: proxyTarget,
          changeOrigin: true,
          ...dropOrigin,
          rewrite: (p: string) => (base === '/' ? p : p.slice(base.length - 1)),
        },
        [`${base}ws`]: {
          target: proxyTarget,
          changeOrigin: true,
          ...dropOrigin,
          ws: true,
          rewrite: (p: string) => (base === '/' ? p : p.slice(base.length - 1)),
        },
      },
    },
    build: {
      outDir: '../jwar-server/jwarsv-sboot/src/main/resources/static',
      emptyOutDir: true,
      manifest: true,
      sourcemap: false,
      rollupOptions: {
        output: {
          manualChunks: {
            react: ['react', 'react-dom', 'react-router-dom'],
            query: ['@tanstack/react-query'],
            stomp: ['@stomp/stompjs'],
          },
        },
      },
    },
  };
});
