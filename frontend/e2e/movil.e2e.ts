import { expect, test } from '@playwright/test'

test('en el móvil se navega con la barra inferior y las oposiciones se abren desde el pie', async ({ page }) => {
  await page.goto('/')
  const barra = page.getByRole('navigation', { name: 'Principal móvil' })
  await expect(barra).toBeVisible()
  await expect(page.getByRole('navigation', { name: 'Principal', exact: true })).toBeHidden()
  await barra.getByRole('link', { name: 'Practicar' }).click()
  await expect(page.getByRole('radiogroup')).toBeVisible()

  await page.getByRole('contentinfo').getByRole('link', { name: 'Oposiciones', exact: true }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Oposiciones' })).toBeVisible()
  // Sin desbordamiento horizontal
  const ancho = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(ancho).toBeLessThanOrEqual(0)
})
