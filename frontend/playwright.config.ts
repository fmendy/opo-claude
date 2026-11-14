import { defineConfig, devices } from '@playwright/test'

/**
 * Pruebas de extremo a extremo contra la aplicación levantada con `docker compose up`
 * (Vite en :5173 con el backend en perfil dev: datos de demostración y botones de usuarios de
 * prueba en /entrar). No arrancan nada: si la aplicación no responde, fallan al primer paso.
 *
 * En local usan el Edge instalado (sin descargar navegadores); en CI, el Chromium de Playwright.
 */
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts',
  fullyParallel: false,
  // El acceso de desarrollo está limitado a 10 por minuto e IP: un solo proceso
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  timeout: 60_000,
  expect: { timeout: 15_000 },
  reporter: process.env.CI ? [['github'], ['html', { open: 'never' }]] : [['list']],
  use: {
    baseURL: process.env.OPO_E2E_URL ?? 'http://localhost:5173',
    locale: 'es-ES',
    timezoneId: 'Europe/Madrid',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    {
      name: 'escritorio',
      testIgnore: ['**/movil.e2e.ts', '**/*.gen.ts'],
      use: { ...devices['Desktop Chrome'], channel: process.env.CI ? undefined : 'msedge' },
    },
    {
      // No es una prueba: genera la guía de usuario con capturas (npm run guia)
      name: 'guia',
      testMatch: '**/*.gen.ts',
      use: { ...devices['Desktop Chrome'], channel: process.env.CI ? undefined : 'msedge' },
    },
    {
      name: 'movil',
      testMatch: '**/movil.e2e.ts',
      use: { ...devices['Pixel 7'], channel: process.env.CI ? undefined : 'msedge' },
    },
  ],
})
