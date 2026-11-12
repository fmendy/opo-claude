import type { components } from '@/api/esquema'

type Grupo = components['schemas']['Grupo']

/** Por debajo de estas respuestas el porcentaje no es fiable y no se ordena como punto débil. */
export const MINIMO_FIABLE = 5

/** Separa los grupos fiables (de peor a mejor porcentaje) de los que tienen pocas respuestas. */
export function ordenarPorDebilidad(grupos: Grupo[]): { fiables: Grupo[]; pocas: Grupo[] } {
  const fiables = grupos
    .filter((g) => (g.cifras?.respuestas ?? 0) >= MINIMO_FIABLE)
    .sort((a, b) => (a.cifras!.porcentajeAcierto ?? 0) - (b.cifras!.porcentajeAcierto ?? 0))
  const pocas = grupos.filter((g) => (g.cifras?.respuestas ?? 0) < MINIMO_FIABLE)
  return { fiables, pocas }
}
