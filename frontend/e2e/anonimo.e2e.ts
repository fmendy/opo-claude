import { expect, test } from '@playwright/test'

test.describe('Sin cuenta', () => {
  test('practica una pregunta y la corrige', async ({ page }) => {
    await page.goto('/practicar')
    const opciones = page.getByRole('radiogroup')
    await expect(opciones).toBeVisible()
    await opciones.getByRole('radio').first().click()
    await page.getByRole('button', { name: 'Corregir' }).click()
    await expect(page.getByText(/^(¡Correcta!|No es correcta)$/)).toBeVisible()
    await page.getByRole('button', { name: 'Siguiente' }).click()
    await expect(page.getByRole('button', { name: 'Corregir' }).or(page.getByRole('button', { name: 'Elige una respuesta' }))).toBeVisible()
  })

  test('busca una oposición y abre su ficha', async ({ page }) => {
    await page.goto('/')
    await page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name: 'Oposiciones' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Oposiciones' })).toBeVisible()
    await page.getByRole('combobox', { name: 'Nivel (subgrupo)' }).selectOption('C1')
    const tarjetas = page.getByRole('list', { name: 'Oposiciones' }).getByRole('link')
    await expect(tarjetas.first()).toBeVisible()
    await expect(tarjetas.first()).toContainText('C1')
    await tarjetas.first().click()
    await expect(page.getByRole('heading', { name: 'Convocatorias' })).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Temario' })).toBeVisible()
    await expect(page.getByRole('main').getByRole('link', { name: /^Practicar \(/ })).toHaveAttribute('href', /\/practicar\?oposicionId=\d+/)
  })

  test('el pie tiene los enlaces de interés y la versión', async ({ page }) => {
    await page.goto('/')
    const pie = page.getByRole('contentinfo')
    await expect(pie.getByRole('link', { name: 'Boletín Oficial del Estado' })).toHaveAttribute('href', 'https://www.boe.es/')
    await expect(pie.getByText(/^Versión \d+\.\d+\.\d+/)).toBeVisible()
    await pie.getByRole('link', { name: 'Contacta con nosotros' }).click()
    await expect(page.getByRole('heading', { name: 'Contacta con nosotros' })).toBeVisible()
  })

  test('hace un examen oficial sin cuenta y ve la nota', async ({ page, request }) => {
    const examenes = (await (await request.get('/api/v1/examenes/oficiales')).json()) as { id: number }[]
    test.skip(examenes.length === 0, 'No hay exámenes oficiales publicados')
    await page.goto(`/examenes/sin-sesion/oficial/${examenes[0].id}`)
    const primera = page.locator('fieldset').first()
    await expect(primera).toBeVisible()
    await primera.getByRole('radio').first().check({ force: true })
    // Sin cuenta se corrige directamente (las respuestas solo están en este navegador)
    await page.getByRole('button', { name: 'Corregir' }).last().click()
    await expect(page.getByText('Tu nota').first()).toBeVisible()
  })
})
