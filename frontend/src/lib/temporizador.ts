/** Fase del temporizador de estudio (tipo Pomodoro). */
export type Fase = 'FOCO' | 'DESCANSO'

/**
 * Estado del temporizador. Se guarda en el navegador para que no se pierda al cambiar de página: con
 * `fin` corre (es la hora a la que acaba), con `restanteMs` está en pausa.
 */
export interface EstadoTemporizador {
  fase: Fase
  focoMin: number
  descansoMin: number
  temaId: number | null
  nota: string
  fin: number | null
  restanteMs: number | null
}

const CLAVE = 'opo-temporizador'

export const DURACIONES_FOCO = [15, 25, 45, 60, 90] as const

export function estadoInicial(): EstadoTemporizador {
  return { fase: 'FOCO', focoMin: 25, descansoMin: 5, temaId: null, nota: '', fin: null, restanteMs: null }
}

/** Lee el estado guardado (sin almacenamiento, o si está dañado, empieza de cero). */
export function leerEstado(): EstadoTemporizador {
  try {
    const guardado = localStorage.getItem(CLAVE)
    return guardado ? { ...estadoInicial(), ...(JSON.parse(guardado) as Partial<EstadoTemporizador>) } : estadoInicial()
  } catch {
    return estadoInicial()
  }
}

export function guardarEstado(e: EstadoTemporizador): void {
  try {
    localStorage.setItem(CLAVE, JSON.stringify(e))
  } catch {
    // Sin almacenamiento (modo privado): el temporizador dura lo que la página
  }
}

/** Milisegundos que quedan de la fase actual en el instante `ahora`. */
export function restante(e: EstadoTemporizador, ahora: number): number {
  if (e.fin !== null) return Math.max(0, e.fin - ahora)
  if (e.restanteMs !== null) return e.restanteMs
  return (e.fase === 'FOCO' ? e.focoMin : e.descansoMin) * 60_000
}

/** «25:00», «4:07». */
export function reloj(ms: number): string {
  const s = Math.ceil(ms / 1000)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

/** «2 h 05 min», «45 min». */
export function horas(minutos: number): string {
  const h = Math.floor(minutos / 60)
  const m = minutos % 60
  return h > 0 ? `${h} h ${String(m).padStart(2, '0')} min` : `${m} min`
}
