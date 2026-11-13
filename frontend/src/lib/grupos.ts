import { useQuery } from '@tanstack/react-query'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'

export type Grupo = components['schemas']['GrupoDto']
export type Invitacion = components['schemas']['InvitacionDto']

export const CLAVE_MIS_INVITACIONES = ['invitaciones', 'mias'] as const
export const CLAVE_MIS_GRUPOS = ['grupos', 'mios'] as const
export const claveGruposEmpresa = (empresaId: number) => ['empresas', empresaId, 'grupos'] as const
export const claveGrupo = (id: number) => ['grupos', id] as const

/** Invitaciones pendientes del usuario a grupos de empresas. */
export function useMisInvitaciones() {
  return useQuery({
    queryKey: CLAVE_MIS_INVITACIONES,
    queryFn: async () => exigir(await api.GET('/api/v1/invitaciones')),
  })
}

/** Grupos en los que está el usuario. */
export function useMisGrupos() {
  return useQuery({
    queryKey: CLAVE_MIS_GRUPOS,
    queryFn: async () => exigir(await api.GET('/api/v1/mis-grupos')),
  })
}
