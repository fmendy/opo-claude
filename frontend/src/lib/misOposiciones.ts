import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { useSesion } from '@/auth/sesion'
import { zonaUsuario } from '@/lib/repaso'

export type OposicionElegida = components['schemas']['OposicionElegida']
export type PlanResumen = components['schemas']['PlanResumen']
export type PlanDto = components['schemas']['PlanDto']

/** Oposiciones que prepara el usuario (vacío sin sesión). */
export function useMisOposiciones() {
  const usuario = useSesion((s) => s.usuario)
  return useQuery({
    queryKey: ['mis-oposiciones'],
    enabled: !!usuario,
    queryFn: async () => exigir(await api.GET('/api/v1/mis-oposiciones')),
    // Es accesorio en las pantallas que lo usan: ante una respuesta inesperada, como si no hubiera ninguna
    select: (d) => (Array.isArray(d) ? d : []),
  })
}

/** Guarda las oposiciones del usuario (sustituye las anteriores). */
export function useFijarMisOposiciones() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: async (oposicionIds: number[]) => exigir(await api.PUT('/api/v1/mis-oposiciones', { body: { oposicionIds } })),
    onSuccess: (mias) => cliente.setQueryData(['mis-oposiciones'], mias),
  })
}

/** Planes de estudio del usuario, del examen más próximo al más lejano. */
export function usePlanesEstudio() {
  const usuario = useSesion((s) => s.usuario)
  return useQuery({
    queryKey: ['planes-estudio'],
    enabled: !!usuario,
    queryFn: async () => exigir(await api.GET('/api/v1/planes-estudio', { params: { query: { zona: zonaUsuario() } } })),
    select: (d) => (Array.isArray(d) ? d : []),
  })
}

/** Por debajo de estas preguntas, un tema se marca como «pocas preguntas» en el plan y en la ficha. */
export const POCAS_PREGUNTAS = 10

/** Enlace a la práctica de unos temas (los de una semana del plan o uno solo). */
export function enlacePracticaTemas(oposicionId: number | undefined, temaIds: number[]): string {
  const p = new URLSearchParams()
  if (oposicionId) p.set('oposicionId', String(oposicionId))
  temaIds.forEach((id) => p.append('temaId', String(id)))
  return `/practicar?${p.toString()}`
}

/** Fecha corta en español («7 dic»). */
export const fechaCorta = (iso?: string) =>
  iso ? new Date(`${iso}T12:00:00`).toLocaleDateString('es-ES', { day: 'numeric', month: 'short' }) : ''
