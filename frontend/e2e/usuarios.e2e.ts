import { expect, test, type Page } from '@playwright/test'
import { entrarComo, unico } from './ayuda'

// El acceso de desarrollo admite 10 peticiones por minuto e IP (2 por inicio de sesión):
// cada papel entra una sola vez y las pruebas de administración comparten la sesión.

test('el opositor hace un examen oficial en modo estudio, lo ve en sus exámenes y no entra en administración', async ({ page, request }) => {
  const examenes = (await (await request.get('/api/v1/examenes/oficiales')).json()) as { id: number; titulo: string }[]
  test.skip(examenes.length === 0, 'No hay exámenes oficiales publicados')
  await entrarComo(page, 'opositor')

  await page.goto(`/examenes/oficiales/${examenes[0].id}`)
  await page.getByRole('button', { name: /Modo estudio/ }).click()
  await page.waitForURL(/\/examenes\/intentos\/\d+/)
  await page.locator('fieldset').first().getByRole('radio').first().check({ force: true })
  await page.getByRole('button', { name: 'Corregir' }).last().click()
  await page.getByRole('button', { name: /^Confirmar/ }).last().click()
  await expect(page.getByText('Tu nota')).toBeVisible()

  await page.goto('/')
  await expect(page.getByText(examenes[0].titulo).first()).toBeVisible()

  await page.goto('/admin/contacto')
  await expect(page.getByRole('heading', { name: 'Mensajes de contacto' })).toBeHidden()
})

test('la empresa ve su academia', async ({ page }) => {
  await entrarComo(page, 'empresa')
  await page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name: 'Mi empresa' }).click()
  await expect(page.getByText('Academia Demo').first()).toBeVisible()
})

test.describe('Administración', () => {
  test.describe.configure({ mode: 'serial' })
  let admin: Page

  test.beforeAll(async ({ browser }) => {
    admin = await (await browser.newContext()).newPage()
    await entrarComo(admin, 'administrador')
  })

  test.afterAll(async () => {
    await admin.context().close()
  })

  test('la cabecera cabe entera con todas las secciones', async () => {
    await admin.goto('/')
    const salir = await admin.getByRole('button', { name: 'Salir' }).boundingBox()
    const ancho = admin.viewportSize()!.width
    expect(salir!.x + salir!.width).toBeLessThanOrEqual(ancho)
  })

  test('un mensaje de contacto llega a la bandeja y se atiende', async ({ page }) => {
    const asunto = unico('Prueba E2E')
    await page.goto('/contacto')
    await page.getByRole('textbox', { name: 'Email' }).fill('e2e@ejemplo.es')
    await page.getByRole('textbox', { name: 'Asunto' }).fill(asunto)
    await page.getByRole('textbox', { name: 'Mensaje' }).fill('Mensaje enviado por la prueba de extremo a extremo.')
    await page.getByRole('button', { name: 'Enviar' }).click()
    await expect(page.getByRole('heading', { name: 'Mensaje enviado' })).toBeVisible()

    await admin.goto('/admin')
    await admin.getByRole('link', { name: /Contacto/ }).click()
    const tarjeta = admin.locator('li').filter({ has: admin.getByRole('heading', { name: asunto }) })
    await expect(tarjeta).toBeVisible()
    await tarjeta.getByRole('textbox', { name: 'Nota interna (opcional)' }).fill('Atendido en la prueba')
    await tarjeta.getByRole('button', { name: 'Marcar como atendido' }).click()
    await expect(tarjeta).toBeHidden()
    await admin.getByRole('button', { name: 'Atendidos' }).click()
    await expect(admin.getByRole('heading', { name: asunto })).toBeVisible()
  })

  test('añade un enlace de interés, aparece en el pie y se borra', async () => {
    const categoria = unico('Categoría E2E')
    const enlace = unico('Enlace E2E')
    await admin.goto('/admin/enlaces')
    await admin.getByRole('textbox', { name: 'Nueva categoría' }).fill(categoria)
    await admin.getByRole('button', { name: 'Crear' }).click()
    await expect(admin.locator(`input[value="${categoria}"]`)).toBeVisible()
    await admin.getByRole('button', { name: 'Nuevo enlace' }).click()
    await admin.getByRole('textbox', { name: 'Texto del enlace' }).fill(enlace)
    await admin.getByRole('combobox', { name: 'Categoría' }).selectOption({ label: categoria })
    await admin.getByRole('textbox', { name: 'Dirección' }).fill('https://example.org/e2e')
    await admin.getByRole('button', { name: 'Guardar', exact: true }).last().click()

    const pie = admin.getByRole('contentinfo')
    await expect(pie.getByRole('link', { name: enlace })).toHaveAttribute('href', 'https://example.org/e2e')

    // Limpieza: el enlace y después la categoría, ya vacía
    const fila = admin.locator('li').filter({ hasText: enlace })
    await fila.getByRole('button', { name: 'Eliminar' }).click()
    await fila.getByRole('button', { name: 'Sí, eliminar' }).click()
    await expect(pie.getByRole('link', { name: enlace })).toBeHidden()
    const cat = admin.locator('li').filter({ has: admin.locator(`input[value="${categoria}"]`) })
    await cat.getByRole('button', { name: 'Eliminar' }).click()
    await cat.getByRole('button', { name: 'Sí, eliminar' }).click()
    await expect(admin.locator(`input[value="${categoria}"]`)).toHaveCount(0)
  })
})
