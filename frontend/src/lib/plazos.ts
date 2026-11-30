/** Estado del plazo de solicitud de una convocatoria respecto a hoy. */
export type EstadoPlazo =
  | { tipo: 'proximo'; inicio: string; dias: number }
  | { tipo: 'abierto'; fin: string; dias: number }
  | { tipo: 'abiertoSinFin'; inicio: string }
  | { tipo: 'cerrado' }

/** Sin fecha de fin conocida, un plazo se da por abierto como mucho estos días desde su inicio. */
const DIAS_SIN_FIN = 45

const DIA = 86_400_000
const local = (iso: string) => new Date(`${iso}T00:00:00`)
const diasEntre = (desde: Date, hasta: Date) => Math.round((hasta.getTime() - desde.getTime()) / DIA)

/**
 * Estado del plazo (fechas «AAAA-MM-DD», ambas incluidas) a fecha de {@code hoy}; {@code null} si no
 * hay fechas o si, sin fecha de fin, empezó hace demasiado para saber si sigue abierto.
 */
export function estadoPlazo(inicio: string | null | undefined, fin: string | null | undefined, hoy = new Date()): EstadoPlazo | null {
  const dia = new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate())
  if (inicio && dia < local(inicio)) return { tipo: 'proximo', inicio, dias: diasEntre(dia, local(inicio)) }
  if (fin) return dia <= local(fin) ? { tipo: 'abierto', fin, dias: diasEntre(dia, local(fin)) } : { tipo: 'cerrado' }
  if (inicio && diasEntre(local(inicio), dia) <= DIAS_SIN_FIN) return { tipo: 'abiertoSinFin', inicio }
  return null
}

/** Fecha «27 de noviembre». */
export const fechaLarga = (iso: string) => local(iso).toLocaleDateString('es-ES', { day: 'numeric', month: 'long' })
