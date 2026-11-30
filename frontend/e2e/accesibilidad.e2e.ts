import AxeBuilder from '@axe-core/playwright'
import { expect, test } from '@playwright/test'

/**
 * Accesibilidad automática (axe-core, reglas WCAG 2.1 A y AA) de las pantallas públicas, con
 * el tema claro y el oscuro (proyecto de escritorio). Falla con las infracciones graves o críticas;
 * las menores salen en el informe como anotación. Las pantallas con sesión se revisan a mano (cada
 * papel solo puede entrar una vez por ejecución por el límite de accesos).
 */
const PANTALLAS = ['/', '/practicar', '/oposiciones', '/examenes', '/contacto', '/entrar', '/privacidad']

for (const tema of ['light', 'dark'] as const) {
  test.describe(`Accesibilidad (tema ${tema === 'light' ? 'claro' : 'oscuro'})`, () => {
    test.use({ colorScheme: tema })

    for (const ruta of PANTALLAS) {
      test(ruta, async ({ page }) => {
        await page.goto(ruta)
        await page.waitForLoadState('networkidle')
        await expect(page.getByRole('main')).toBeVisible()
        const resultado = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
        const graves = resultado.violations.filter((v) => v.impact === 'serious' || v.impact === 'critical')
        const menores = resultado.violations.filter((v) => !graves.includes(v))
        if (menores.length > 0) {
          test.info().annotations.push({ type: 'axe', description: menores.map((v) => `${v.id} (${v.nodes.length})`).join(', ') })
        }
        expect(
          graves.map((v) => ({ regla: v.id, impacto: v.impact, ayuda: v.help, nodos: v.nodes.slice(0, 3).map((n) => n.target.join(' ')) })),
        ).toEqual([])
      })
    }
  })
}
