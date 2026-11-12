import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { NoEncontrada } from '@/paginas/Sencillas'
import { tieneRol, useSesion } from './sesion'

/**
 * Solo muestra el contenido con sesión iniciada y, si se indica, con un rol. Es una
 * comodidad de la interfaz: los permisos reales los aplica siempre el servidor. Sin el
 * rol se muestra "no encontrada", igual que hace la API.
 */
export function RutaProtegida({ children, rol }: { children: ReactNode; rol?: 'OPOSITOR' | 'EMPRESA' | 'ADMINISTRADOR' }) {
  const usuario = useSesion((s) => s.usuario)
  const ubicacion = useLocation()
  if (!usuario) return <Navigate to="/entrar" replace state={{ desde: ubicacion.pathname }} />
  if (rol && !tieneRol(usuario, rol)) return <NoEncontrada />
  return children
}
