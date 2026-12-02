import { tareasDeHoy } from './hoy'

describe('tareas de hoy', () => {
  it('ordena lo pendiente por prioridad y deja lo hecho al final', () => {
    const tareas = tareasDeHoy({
      examen: { id: 9, titulo: 'Simulacro' },
      repaso: { pendientes: 120, hechas: 70, limite: 80 },
      plan: { id: 2, oposicionId: 4, temas: [{ temaId: 1, completado: true }, { temaId: 3, completado: false }] },
      objetivo: { hoy: 25, objetivo: 20 },
      sinClasificar: 6,
      minutosEstudio: 0,
    })
    expect(tareas.map((x) => [x.clave, x.hecha, x.n])).toEqual([
      ['examen', false, 0],
      ['repaso', false, 10],
      ['plan', false, 1],
      ['errores', false, 6],
      ['estudio', false, 0],
      ['objetivo', true, 0],
    ])
    expect(tareas[0]!.enlace).toBe('/examenes/intentos/9')
    expect(tareas[2]!.enlace).toBe('/practicar?oposicionId=4&temaId=3')
  })

  it('con el tope del repaso cumplido o sin datos', () => {
    const tareas = tareasDeHoy({ repaso: { pendientes: 50, hechas: 80, limite: 80 }, objetivo: { hoy: 3, objetivo: 20 }, sinClasificar: 0, minutosEstudio: 45 })
    expect(tareas.map((x) => [x.clave, x.hecha])).toEqual([
      ['objetivo', false],
      ['repaso', true],
      ['estudio', true],
    ])
    expect(tareas[0]!.enlace).toBe('/practicar?bloque=17')
    expect(tareasDeHoy({ sinClasificar: 0, minutosEstudio: 0 }).map((x) => x.clave)).toEqual(['estudio'])
  })
})
