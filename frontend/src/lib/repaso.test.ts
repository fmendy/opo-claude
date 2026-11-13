import i18n from '@/i18n'
import { aCorreccion } from './repaso'

const t = i18n.t.bind(i18n)

describe('aCorreccion', () => {
  it('dice cuándo vuelve la pregunta al repaso', () => {
    const c = aCorreccion(
      { correcta: false, opcionCorrectaId: 7, guardada: true, repaso: { caja: 1, intervaloDias: 1 }, fundamentos: [{ normaTitulo: 'Constitución Española', articulo: 'art. 57', url: 'https://www.boe.es/x' }] },
      t,
    )
    expect(c.opcionCorrectaId).toBe(7)
    expect(c.nota).toBe('Caja 1: vuelve a tu repaso mañana.')
    expect(c.fundamentos).toEqual([{ texto: 'Constitución Española, art. 57', url: 'https://www.boe.es/x' }])
    expect(aCorreccion({ guardada: true, repaso: { caja: 3, intervaloDias: 7 } }, t).nota).toBe('Caja 3: vuelve a tu repaso dentro de 7 días.')
  })

  it('sin sesión avisa de que no se guarda', () => {
    expect(aCorreccion({ guardada: false }, t).nota).toBe(t('practicar.sinGuardar'))
  })
})
