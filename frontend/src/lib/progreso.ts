import { useQuery } from '@tanstack/react-query'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { zonaUsuario } from '@/lib/repaso'

export type Progreso = components['schemas']['Progreso']
export type Medalla = components['schemas']['Medalla']

export const CLAVE_PROGRESO = ['progreso'] as const

/** Racha, objetivo, medallas y progreso del usuario, en su zona horaria. */
export function useProgreso() {
  return useQuery({
    queryKey: CLAVE_PROGRESO,
    queryFn: async () => exigir(await api.GET('/api/v1/progreso', { params: { query: { zona: zonaUsuario() } } })),
  })
}

/** Porcentaje acotado a 0–100 para pintar barras. */
export function porcentaje(valor: number, total: number) {
  return total > 0 ? Math.max(0, Math.min(100, (valor / total) * 100)) : 0
}
