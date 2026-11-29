import { lineasResumen, porAccion, sinCambios, type ResumenPaquete } from './paquetes'

const vacio: ResumenPaquete = {
  normasNuevas: 0, oposicionesNuevas: 0, temasNuevos: 0, categoriasNuevas: 0, preguntasNuevas: 0, preguntasModificadas: 0,
  preguntasAdoptadas: 0, preguntasSinCambios: 0, preguntasOmitidas: 0, examenesNuevos: 0, plantillasNuevas: 0, errores: 0, avisos: 0,
}

describe('paquetes', () => {
  it('muestra solo los recuentos que no son cero, empezando por las preguntas', () => {
    expect(lineasResumen({ ...vacio, errores: 1, preguntasNuevas: 3, preguntasSinCambios: 900 })).toEqual([
      { clave: 'preguntasNuevas', valor: 3 },
      { clave: 'preguntasSinCambios', valor: 900 },
      { clave: 'errores', valor: 1 },
    ])
    expect(lineasResumen(undefined)).toEqual([])
  })

  it('un paquete sin cambios solo tiene preguntas iguales (y quizá avisos)', () => {
    expect(sinCambios({ ...vacio, preguntasSinCambios: 900, avisos: 1 })).toBe(true)
    expect(sinCambios({ ...vacio, preguntasSinCambios: 900, temasNuevos: 1 })).toBe(false)
    expect(sinCambios({ ...vacio, errores: 1 })).toBe(false)
    expect(sinCambios({ ...vacio, preguntasSinCambios: 900, convocatoriasModificadas: 2 })).toBe(false)
    expect(sinCambios({ ...vacio, preguntasSinCambios: 900, temasModificados: 1 })).toBe(false)
  })

  it('agrupa las preguntas por lo que les pasaría, en orden fijo', () => {
    const grupos = porAccion([
      { clave: 'A', accion: 'NUEVA' },
      { clave: 'B', accion: 'MODIFICADA' },
      { clave: 'C', accion: 'NUEVA' },
    ])
    expect([...grupos.keys()]).toEqual(['MODIFICADA', 'ADOPTADA', 'NUEVA', 'OMITIDA'])
    expect(grupos.get('NUEVA')?.map((p) => p.clave)).toEqual(['A', 'C'])
  })
})
