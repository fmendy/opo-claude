import { enlacePracticaTemas } from '@/lib/misOposiciones'

/** Lo que se sabe del día del usuario para proponerle tareas. */
export interface DatosHoy {
  /** Examen empezado y sin terminar. */
  examen?: { id: number; titulo: string } | null
  repaso?: { pendientes: number; hechas: number; limite?: number | null } | null
  /** Plan con el examen por delante y sus temas de esta semana. */
  plan?: { id: number; oposicionId: number; temas: { temaId: number; completado: boolean }[] } | null
  /** Objetivo diario de preguntas (si lo tiene activado). */
  objetivo?: { hoy: number; objetivo: number } | null
  sinClasificar: number
  minutosEstudio: number
}

export type ClaveTarea = 'examen' | 'repaso' | 'plan' | 'objetivo' | 'errores' | 'estudio'

export interface Tarea {
  clave: ClaveTarea
  hecha: boolean
  /** Número que va en el texto (preguntas, temas, minutos…). */
  n: number
  enlace: string
  /** Título del examen a medias. */
  titulo?: string
}

/**
 * Tareas del día en orden de prioridad: primero lo pendiente (terminar el examen empezado, el repaso de hoy
 * hasta el tope, los temas de la semana del plan, el objetivo diario, clasificar los fallos y estudiar) y
 * después lo ya hecho.
 */
export function tareasDeHoy(d: DatosHoy): Tarea[] {
  const tareas: Tarea[] = []
  if (d.examen) tareas.push({ clave: 'examen', hecha: false, n: 0, enlace: `/examenes/intentos/${d.examen.id}`, titulo: d.examen.titulo })
  if (d.repaso && (d.repaso.pendientes > 0 || d.repaso.hechas > 0)) {
    const margen = d.repaso.limite ? Math.max(0, d.repaso.limite - d.repaso.hechas) : d.repaso.pendientes
    const quedan = Math.min(d.repaso.pendientes, margen)
    tareas.push({ clave: 'repaso', hecha: quedan === 0, n: quedan, enlace: '/repaso' })
  }
  if (d.plan && d.plan.temas.length > 0) {
    const pendientes = d.plan.temas.filter((x) => !x.completado)
    tareas.push({
      clave: 'plan',
      hecha: pendientes.length === 0,
      n: pendientes.length,
      enlace: pendientes.length > 0 ? enlacePracticaTemas(d.plan.oposicionId, pendientes.map((x) => x.temaId)) : `/plan/${d.plan.id}`,
    })
  }
  if (d.objetivo && d.objetivo.objetivo > 0) {
    const faltan = Math.max(0, d.objetivo.objetivo - d.objetivo.hoy)
    tareas.push({ clave: 'objetivo', hecha: faltan === 0, n: faltan, enlace: `/practicar?bloque=${Math.min(50, Math.max(10, faltan))}` })
  }
  if (d.sinClasificar > 0) tareas.push({ clave: 'errores', hecha: false, n: d.sinClasificar, enlace: '/repaso/errores?motivo=SIN' })
  tareas.push({ clave: 'estudio', hecha: d.minutosEstudio > 0, n: d.minutosEstudio, enlace: '/estudio' })
  return [...tareas.filter((x) => !x.hecha), ...tareas.filter((x) => x.hecha)]
}
