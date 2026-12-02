/** Tamaños de bloque de práctica que se ofrecen (0 = práctica libre, sin bloque). */
export const TAMANOS_BLOQUE = [0, 10, 20, 30, 50] as const

/** Una pregunta fallada o en blanco de un bloque, para revisarla al final. */
export interface FalloBloque {
  preguntaId: number
  enunciado: string
  correcta: string
  elegida: string | null
}

/** Marcador de un bloque de práctica en curso. */
export interface Bloque {
  tamano: number
  hechas: number
  aciertos: number
  fallos: number
  blancos: number
  dudosas: number
  tiempoMs: number
  fallados: FalloBloque[]
}

export function nuevoBloque(tamano: number): Bloque {
  return { tamano, hechas: 0, aciertos: 0, fallos: 0, blancos: 0, dudosas: 0, tiempoMs: 0, fallados: [] }
}

/** Anota una respuesta corregida (las de desarrollo no cuentan: no se corrigen). */
export function anotar(
  b: Bloque,
  r: { acierto: boolean; enBlanco: boolean; dudosa: boolean; tiempoMs: number; fallo?: FalloBloque },
): Bloque {
  return {
    ...b,
    hechas: b.hechas + 1,
    aciertos: b.aciertos + (r.acierto ? 1 : 0),
    fallos: b.fallos + (!r.acierto && !r.enBlanco ? 1 : 0),
    blancos: b.blancos + (r.enBlanco ? 1 : 0),
    dudosas: b.dudosas + (r.dudosa ? 1 : 0),
    tiempoMs: b.tiempoMs + Math.min(r.tiempoMs, 300_000),
    fallados: r.acierto || !r.fallo ? b.fallados : [...b.fallados, r.fallo],
  }
}

/** Si el bloque ya tiene todas sus preguntas. */
export function bloqueTerminado(b: Bloque | null): boolean {
  return !!b && b.tamano > 0 && b.hechas >= b.tamano
}

/** «12 min 30 s» o «45 s». */
export function duracion(ms: number): string {
  const s = Math.round(ms / 1000)
  const m = Math.floor(s / 60)
  return m > 0 ? `${m} min ${s % 60} s` : `${s} s`
}
