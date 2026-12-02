import { anotar, bloqueTerminado, duracion, nuevoBloque } from './bloque'

describe('bloques de práctica', () => {
  it('cuenta aciertos, fallos, blancos, dudas y tiempo, y guarda las falladas', () => {
    let b = nuevoBloque(3)
    expect(bloqueTerminado(b)).toBe(false)
    b = anotar(b, { acierto: true, enBlanco: false, dudosa: true, tiempoMs: 20_000 })
    b = anotar(b, {
      acierto: false,
      enBlanco: false,
      dudosa: false,
      tiempoMs: 600_000,
      fallo: { preguntaId: 1, enunciado: '¿Uno?', correcta: 'Sí', elegida: 'No' },
    })
    b = anotar(b, {
      acierto: false,
      enBlanco: true,
      dudosa: false,
      tiempoMs: 5_000,
      fallo: { preguntaId: 2, enunciado: '¿Dos?', correcta: 'Sí', elegida: null },
    })
    expect(b).toMatchObject({ hechas: 3, aciertos: 1, fallos: 1, blancos: 1, dudosas: 1 })
    // Cada respuesta cuenta como mucho 5 minutos
    expect(b.tiempoMs).toBe(325_000)
    expect(b.fallados.map((f) => f.preguntaId)).toEqual([1, 2])
    expect(bloqueTerminado(b)).toBe(true)
    expect(bloqueTerminado(null)).toBe(false)
  })

  it('escribe la duración', () => {
    expect(duracion(45_000)).toBe('45 s')
    expect(duracion(750_000)).toBe('12 min 30 s')
  })
})
