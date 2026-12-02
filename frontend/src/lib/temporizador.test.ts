import { estadoInicial, guardarEstado, horas, leerEstado, reloj, restante } from './temporizador'

describe('temporizador de estudio', () => {
  afterEach(() => localStorage.clear())

  it('calcula lo que queda parado, en pausa y en marcha', () => {
    const e = estadoInicial()
    expect(restante(e, 0)).toBe(25 * 60_000)
    expect(restante({ ...e, restanteMs: 90_000 }, 0)).toBe(90_000)
    expect(restante({ ...e, fin: 10_000 }, 4_000)).toBe(6_000)
    expect(restante({ ...e, fin: 10_000 }, 20_000)).toBe(0)
    expect(restante({ ...e, fase: 'DESCANSO' }, 0)).toBe(5 * 60_000)
  })

  it('se guarda en el navegador y sobrevive a un estado dañado', () => {
    guardarEstado({ ...estadoInicial(), focoMin: 45, temaId: 3 })
    expect(leerEstado()).toMatchObject({ focoMin: 45, temaId: 3, fase: 'FOCO' })
    localStorage.setItem('opo-temporizador', '{roto')
    expect(leerEstado()).toEqual(estadoInicial())
  })

  it('escribe el reloj y las horas', () => {
    expect(reloj(25 * 60_000)).toBe('25:00')
    expect(reloj(247_000)).toBe('4:07')
    expect(horas(45)).toBe('45 min')
    expect(horas(125)).toBe('2 h 05 min')
  })
})
