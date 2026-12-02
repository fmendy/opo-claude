import { useState } from 'react'

const CLAVE = 'opo-primeros-pasos'

/** Respuestas con las que se da por hecho el paso de las primeras preguntas. */
export const PRIMERAS_PREGUNTAS = 10

/** Estado guardado en el navegador: si ya los terminó o saltó, y si dejó el plan para más tarde. */
interface Guardado {
  hecho: boolean
  sinPlan: boolean
}

function leer(): Guardado {
  try {
    return { hecho: false, sinPlan: false, ...(JSON.parse(localStorage.getItem(CLAVE) ?? '{}') as Partial<Guardado>) }
  } catch {
    return { hecho: false, sinPlan: false }
  }
}

function escribir(g: Guardado): void {
  try {
    localStorage.setItem(CLAVE, JSON.stringify(g))
  } catch {
    // Sin almacenamiento: los primeros pasos vuelven a salir hasta completarlos
  }
}

/** Datos del usuario que dicen qué pasos ha hecho ya. */
export interface DatosPasos {
  oposiciones: number
  planes: number
  respuestas: number
}

export type Paso = 'oposicion' | 'plan' | 'preguntas' | 'visita'

/** El primer paso pendiente (la visita rápida es el último). */
export function pasoActual(d: DatosPasos, sinPlan: boolean): Paso {
  if (d.oposiciones === 0) return 'oposicion'
  if (d.planes === 0 && !sinPlan) return 'plan'
  if (d.respuestas < PRIMERAS_PREGUNTAS) return 'preguntas'
  return 'visita'
}

/** Primeros pasos del usuario: visibles hasta que los termina o los salta (se recuerda en el navegador). */
export function usePrimerosPasos() {
  const [guardado, setGuardado] = useState(leer)
  const cambiar = (g: Guardado) => {
    setGuardado(g)
    escribir(g)
  }
  return {
    hecho: guardado.hecho,
    sinPlan: guardado.sinPlan,
    terminar: () => cambiar({ ...guardado, hecho: true }),
    saltarPlan: () => cambiar({ ...guardado, sinPlan: true }),
  }
}
