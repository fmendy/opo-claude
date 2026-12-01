import type { components } from '@/api/esquema'

type Esquemas = components['schemas']

export type PreguntaIntento = Esquemas['PreguntaIntento']
export type Seccion = Esquemas['SeccionDto']
export type Resultado = Esquemas['Resultado']
export type AnalisisDudas = Esquemas['AnalisisDudas']
export type Intento = Esquemas['IntentoDto']
export type IntentoResumen = Esquemas['IntentoResumen']
export type ExamenOficial = Esquemas['ExamenOficialDto']
export type ExamenOficialResumen = Esquemas['ExamenOficialResumen']
export type Plantilla = Esquemas['PlantillaDto']
export type PlantillaResumen = Esquemas['PlantillaResumen']
export type Regla = Esquemas['ReglaPeticion']

/** Respuestas por número de orden: id de la opción o null (en blanco). */
export type Respuestas = Record<number, number | null>

export const LETRAS = 'abcdef'

/** Nota con hasta dos decimales y coma decimal. */
export function formatearNota(n: number | null | undefined): string {
  if (n === null || n === undefined) return '—'
  return n.toLocaleString('es-ES', { maximumFractionDigits: 2 })
}

/** Puntos de la puntuación (hasta cuatro decimales: 0,3333 = un tercio). */
export function formatearPuntos(n: number | null | undefined): string {
  if (n === null || n === undefined) return '—'
  return n.toLocaleString('es-ES', { maximumFractionDigits: 4 })
}

/** Segundos como h:mm:ss o mm:ss. */
export function formatearTiempo(segundos: number): string {
  const s = Math.max(0, Math.floor(segundos))
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const ss = String(s % 60).padStart(2, '0')
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${ss}` : `${m}:${ss}`
}

/** Respuestas guardadas en un intento. */
export function respuestasDe(preguntas: PreguntaIntento[]): Respuestas {
  const r: Respuestas = {}
  for (const p of preguntas) {
    if (p.orden !== undefined) r[p.orden] = p.opcionElegidaId ?? null
  }
  return r
}

/**
 * Respuestas que hay que enviar en un guardado: las que cambian y las que solo cambian la marca
 * «Dudo» (estas llevan la respuesta que ya tenían, porque una respuesta sin opción la deja en blanco).
 */
export function cambios(
  respuestas: ReadonlyMap<number, number | null>,
  dudas: ReadonlyMap<number, boolean>,
  actuales: Respuestas,
): { orden: number; opcionId?: number; dudosa?: boolean }[] {
  const ordenes = new Set([...respuestas.keys(), ...dudas.keys()])
  return [...ordenes].map((orden) => {
    const opcionId = respuestas.has(orden) ? respuestas.get(orden) : actuales[orden]
    return { orden, opcionId: opcionId ?? undefined, dudosa: dudas.get(orden) }
  })
}

/** Cuántas preguntas tienen respuesta. */
export function contarRespondidas(respuestas: Respuestas): number {
  return Object.values(respuestas).filter((v) => v !== null && v !== undefined).length
}

/** Clave de idempotencia para una corrección (se reutiliza en los reintentos). */
export function nuevaClave(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(36).slice(2)}`
}

export interface Puntuacion {
  duracionMinutos: string
  puntosAcierto: string
  puntosFallo: string
  puntosBlanco: string
}

export const puntuacionPorDefecto: Puntuacion = { duracionMinutos: '', puntosAcierto: '1', puntosFallo: '0.3333', puntosBlanco: '0' }

/** Convierte los campos de texto a números (vacío = sin valor). */
export function numero(s: string): number | undefined {
  const n = Number(s.replace(',', '.'))
  return s.trim() === '' || !Number.isFinite(n) ? undefined : n
}
