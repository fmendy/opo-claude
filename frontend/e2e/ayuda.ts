import { expect, type Page } from '@playwright/test'

export type Papel = 'opositor' | 'empresa' | 'administrador'

/**
 * Entra con el botón del usuario de prueba de /entrar (solo existe con Vite y el backend en
 * perfil dev) y, si la política vigente aún no está aceptada, la acepta.
 */
export async function entrarComo(page: Page, papel: Papel) {
  await page.goto('/entrar')
  await page.getByRole('button', { name: new RegExp(`Entrar como ${papel}`) }).click()
  await expect(page.getByRole('button', { name: 'Salir' })).toBeVisible()
  await page.waitForLoadState('networkidle')
  const casilla = page.getByRole('checkbox', { name: /He leído y acepto/ })
  if (await casilla.isVisible()) {
    await casilla.check()
    await page.getByRole('button', { name: 'Aceptar y continuar' }).click()
    await expect(casilla).toBeHidden()
  }
}

/** Texto único por ejecución, para encontrar después lo que crea la prueba. */
export const unico = (prefijo: string) => `${prefijo} ${Date.now().toString(36)}`
