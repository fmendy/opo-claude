import type { components } from '@/api/esquema'

export type ResumenPaquete = components['schemas']['ResumenPaquete']
export type CambioPreguntaPaquete = components['schemas']['CambioPreguntaPaquete']

/** Recuentos de la vista previa, en el orden en que se muestran (clave de traducción y valor). */
const CLAVES_RESUMEN = [
  'preguntasNuevas',
  'preguntasModificadas',
  'preguntasAdoptadas',
  'preguntasOmitidas',
  'preguntasSinCambios',
  'oposicionesNuevas',
  'convocatoriasNuevas',
  'convocatoriasModificadas',
  'temasNuevos',
  'temasModificados',
  'normasNuevas',
  'categoriasNuevas',
  'examenesNuevos',
  'plantillasNuevas',
  'errores',
  'avisos',
] as const

export type ClaveResumen = (typeof CLAVES_RESUMEN)[number]

/** Los recuentos que no son cero. */
export function lineasResumen(resumen: ResumenPaquete | undefined): { clave: ClaveResumen; valor: number }[] {
  if (!resumen) return []
  return CLAVES_RESUMEN.map((clave) => ({ clave, valor: resumen[clave] ?? 0 })).filter((l) => l.valor > 0)
}

/** Si aplicar el paquete no crearía ni cambiaría nada. */
export function sinCambios(resumen: ResumenPaquete | undefined): boolean {
  if (!resumen) return false
  return lineasResumen(resumen).every((l) => l.clave === 'preguntasSinCambios' || l.clave === 'avisos')
}

/** Orden en que se agrupan las preguntas de la vista previa. */
export const ACCIONES_PREGUNTA = ['MODIFICADA', 'ADOPTADA', 'NUEVA', 'OMITIDA'] as const

/** Las preguntas de la vista previa agrupadas por lo que les pasaría. */
export function porAccion(preguntas: CambioPreguntaPaquete[] | undefined): Map<string, CambioPreguntaPaquete[]> {
  const grupos = new Map<string, CambioPreguntaPaquete[]>(ACCIONES_PREGUNTA.map((a) => [a, []]))
  for (const p of preguntas ?? []) grupos.get(p.accion ?? '')?.push(p)
  return grupos
}

/** Mientras se aplica, la pantalla vuelve a consultar el paquete. */
export const enCurso = (estado: string | undefined) => estado === 'APLICANDO'

/** Nombre del fichero exportado (el servidor propone el suyo, con la fecha). */
export const nombreExportacion = (clave?: string) => `paquete-contenido-${clave ?? 'completo'}.json`
