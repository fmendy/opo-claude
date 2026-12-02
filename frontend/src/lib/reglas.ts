import type { Regla } from '@/lib/examenes'

export type Ambito = 'oposicion' | 'tema' | 'categoria'

/** Regla en edición: el ámbito elegido y, para un tema, también su oposición. */
export interface ReglaEditable {
  ambito: Ambito
  oposicionId: number | null
  temaId: number | null
  categoriaId: number | null
  numPreguntas: number
}

/** Reglas como máximo en una plantilla aleatoria (igual que `PlantillaDtos.MAXIMO_REGLAS` del backend). */
export const MAXIMO_REGLAS = 30

export const reglaVacia = (): ReglaEditable => ({ ambito: 'oposicion', oposicionId: null, temaId: null, categoriaId: null, numPreguntas: 10 })

/** Regla lista para enviar, o null si está incompleta. */
export function aPeticion(r: ReglaEditable): Regla | null {
  if (r.ambito === 'oposicion') return r.oposicionId ? { oposicionId: r.oposicionId, numPreguntas: r.numPreguntas } : null
  if (r.ambito === 'tema') return r.temaId ? { temaId: r.temaId, numPreguntas: r.numPreguntas } : null
  return r.categoriaId ? { categoriaId: r.categoriaId, numPreguntas: r.numPreguntas } : null
}

/** Regla recibida del servidor en edición (la oposición de un tema no viene: se elige de nuevo si se cambia). */
export function deRegla(r: { categoriaId?: number; temaId?: number; oposicionId?: number; numPreguntas?: number }): ReglaEditable {
  return {
    ambito: r.categoriaId ? 'categoria' : r.temaId ? 'tema' : 'oposicion',
    oposicionId: r.oposicionId ?? null,
    temaId: r.temaId ?? null,
    categoriaId: r.categoriaId ?? null,
    numPreguntas: r.numPreguntas ?? 10,
  }
}

/** Preguntas propias con las que se puede generar un examen (el servidor las lee al sortear). */
export const ORIGENES_PERSONALES = ['FALLADAS', 'DUDOSAS', 'FLOJAS'] as const
export type OrigenPersonal = (typeof ORIGENES_PERSONALES)[number]
