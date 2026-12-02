import { aPeticion, dePeticion, guardarUltimos, leerUltimos, SIN_FILTROS, sinFiltros } from './filtrosPractica'
import { pasoActual } from './primerosPasos'

describe('primeros pasos', () => {
  it('avanza de la oposición al plan, a las preguntas y a la visita', () => {
    expect(pasoActual({ oposiciones: 0, planes: 0, respuestas: 0 }, false)).toBe('oposicion')
    expect(pasoActual({ oposiciones: 1, planes: 0, respuestas: 0 }, false)).toBe('plan')
    expect(pasoActual({ oposiciones: 1, planes: 0, respuestas: 0 }, true)).toBe('preguntas')
    expect(pasoActual({ oposiciones: 1, planes: 1, respuestas: 9 }, false)).toBe('preguntas')
    expect(pasoActual({ oposiciones: 1, planes: 1, respuestas: 10 }, false)).toBe('visita')
  })
})

describe('filtros de práctica', () => {
  afterEach(() => localStorage.clear())

  it('ida y vuelta con el servidor y sin campos vacíos', () => {
    const f = { ...SIN_FILTROS, oposicionId: 3, temaIds: [1, 2], normaId: 5, articuloDesde: 1, articuloHasta: 30, soloNuevas: true }
    expect(aPeticion(SIN_FILTROS)).toEqual({ temaIds: [], categoriaIds: [], incluirDesarrollo: false })
    expect(dePeticion(aPeticion(f))).toEqual(f)
    expect(sinFiltros(SIN_FILTROS)).toBe(true)
    expect(sinFiltros({ ...SIN_FILTROS, normaId: 5 })).toBe(false)
  })

  it('recuerda los últimos filtros sin las favoritas de un grupo', () => {
    expect(leerUltimos()).toBeNull()
    guardarUltimos({ ...SIN_FILTROS, oposicionId: 7, grupoId: 4 })
    expect(leerUltimos()).toEqual({ ...SIN_FILTROS, oposicionId: 7 })
    localStorage.setItem('opo-ultimos-filtros', '{roto')
    expect(leerUltimos()).toBeNull()
  })
})
