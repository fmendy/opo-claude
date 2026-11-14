/// <reference types="vitest/config" />
import { fileURLToPath, URL } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'
import { readFileSync } from 'node:fs'

// https://vite.dev/config/
export default defineConfig({
  // Número de versión que se muestra en el pie (el de package.json)
  define: { __VERSION_APP__: JSON.stringify(JSON.parse(readFileSync(new URL('./package.json', import.meta.url), 'utf-8')).version) },
  plugins: [
    react(),
    tailwindcss(),
    VitePWA({
      registerType: 'autoUpdate',
      // Script externo (no inline) para cumplir la CSP de Nginx.
      injectRegister: 'script-defer',
      includeAssets: ['favicon.svg'],
      manifest: {
        name: 'Oposiciones',
        short_name: 'Oposiciones',
        description: 'Prepara tus oposiciones: preguntas, exámenes y estadísticas.',
        lang: 'es',
        theme_color: '#2b3bb0',
        background_color: '#f7f6f2',
        display: 'standalone',
        start_url: '/',
        icons: [
          { src: 'icono.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any maskable' },
        ],
      },
      workbox: {
        // La API nunca se cachea en el service worker: los datos siempre vienen del servidor.
        navigateFallbackDenylist: [/^\/api\//, /\.pdf$/],
      },
    }),
  ],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    port: 5173,
    // En Docker sobre Windows o macOS no llegan los avisos de cambio de fichero: se sondea
    watch: process.env.OPO_VITE_SONDEO === 'true' ? { usePolling: true, interval: 300 } : undefined,
    proxy: {
      '/api': { target: process.env.OPO_API_URL ?? 'http://localhost:8080', changeOrigin: false },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    css: false,
  },
})
