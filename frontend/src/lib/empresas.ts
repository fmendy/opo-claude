import { useQuery } from '@tanstack/react-query'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'

export type Empresa = components['schemas']['EmpresaDto']
export type EstadoEmpresa = 'PENDIENTE_VERIFICACION' | 'VERIFICADA' | 'RECHAZADA' | 'SUSPENDIDA'

export const CLAVE_MIS_EMPRESAS = ['empresas', 'mias'] as const

/** Empresas a las que pertenece el usuario, con su rol. */
export function useMisEmpresas() {
  return useQuery({
    queryKey: CLAVE_MIS_EMPRESAS,
    queryFn: async () => exigir(await api.GET('/api/v1/empresas/mias')),
  })
}

/** Clases de la etiqueta de estado. */
export const COLOR_ESTADO: Record<EstadoEmpresa, string> = {
  PENDIENTE_VERIFICACION: 'bg-acento/20',
  VERIFICADA: 'bg-acierto-suave',
  RECHAZADA: 'bg-fallo-suave',
  SUSPENDIDA: 'bg-fallo-suave',
}
