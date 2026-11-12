import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useSesion } from './sesion'

/**
 * Solo muestra el contenido con sesión iniciada. Es una comodidad de la interfaz:
 * los permisos reales los aplica siempre el servidor.
 */
export function RutaProtegida({ children }: { children: ReactNode }) {
  const usuario = useSesion((s) => s.usuario)
  const ubicacion = useLocation()
  if (!usuario) return <Navigate to="/entrar" replace state={{ desde: ubicacion.pathname }} />
  return children
}
