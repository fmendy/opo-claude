import { estadoPlazo } from './plazos'

const hoy = new Date(2026, 11, 10) // 10 de diciembre de 2026

describe('estadoPlazo', () => {
  it('sabe si el plazo está por abrir, abierto, en su último día o cerrado', () => {
    expect(estadoPlazo('2026-12-15', '2027-01-10', hoy)).toEqual({ tipo: 'proximo', inicio: '2026-12-15', dias: 5 })
    expect(estadoPlazo('2026-11-27', '2026-12-28', hoy)).toEqual({ tipo: 'abierto', fin: '2026-12-28', dias: 18 })
    expect(estadoPlazo('2026-11-27', '2026-12-10', hoy)).toEqual({ tipo: 'abierto', fin: '2026-12-10', dias: 0 })
    expect(estadoPlazo('2025-12-23', '2026-01-22', hoy)).toEqual({ tipo: 'cerrado' })
  })

  it('sin fecha de fin, solo lo da por abierto durante un tiempo razonable', () => {
    expect(estadoPlazo('2026-11-27', null, hoy)).toEqual({ tipo: 'abiertoSinFin', inicio: '2026-11-27' })
    expect(estadoPlazo('2026-01-01', null, hoy)).toBeNull()
    expect(estadoPlazo(null, null, hoy)).toBeNull()
  })
})
