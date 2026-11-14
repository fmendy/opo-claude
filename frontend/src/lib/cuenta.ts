import { useQuery } from '@tanstack/react-query'
import { api, exigir } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'

export const CLAVE_CUENTA = ['cuenta'] as const

/** Datos de la cuenta del usuario con sesión (incluye si debe aceptar la política vigente). */
export function useCuenta() {
  const usuario = useSesion((s) => s.usuario)
  return useQuery({
    queryKey: CLAVE_CUENTA,
    enabled: usuario !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/cuenta')),
  })
}
