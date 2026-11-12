import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'

/** Datos del usuario extraídos del JWT (solo para la interfaz; el servidor decide los permisos). */
export interface UsuarioSesion {
  id: number
  nick: string
  roles: string[]
}

interface EstadoSesion {
  /** JWT de acceso: solo en memoria, dura 15 minutos. */
  tokenAcceso: string | null
  /** Token de refresco rotatorio: persiste para mantener la sesión entre visitas. */
  tokenRefresco: string | null
  usuario: UsuarioSesion | null
  iniciar: (tokenAcceso: string, tokenRefresco: string) => void
  cerrar: () => void
}

/** Decodifica el payload de un JWT sin verificarlo (la verificación es del servidor). */
export function leerJwt(token: string): UsuarioSesion | null {
  try {
    const payload = token.split('.')[1]
    if (!payload) return null
    const json = JSON.parse(
      new TextDecoder().decode(Uint8Array.from(atob(payload.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0))),
    ) as { sub: string; nick: string; roles?: string[] }
    return { id: Number(json.sub), nick: json.nick, roles: json.roles ?? [] }
  } catch {
    return null
  }
}

export const useSesion = create<EstadoSesion>()(
  persist(
    (set) => ({
      tokenAcceso: null,
      tokenRefresco: null,
      usuario: null,
      iniciar: (tokenAcceso, tokenRefresco) => set({ tokenAcceso, tokenRefresco, usuario: leerJwt(tokenAcceso) }),
      cerrar: () => set({ tokenAcceso: null, tokenRefresco: null, usuario: null }),
    }),
    {
      name: 'opo-sesion',
      storage: createJSONStorage(() => localStorage),
      // El JWT de acceso no se persiste: al volver se obtiene uno nuevo con el refresco.
      partialize: (s) => ({ tokenRefresco: s.tokenRefresco, usuario: s.usuario }),
    },
  ),
)

/** Indica si el usuario tiene un rol concreto (solo para mostrar u ocultar opciones). */
export function tieneRol(usuario: UsuarioSesion | null, rol: 'OPOSITOR' | 'EMPRESA' | 'ADMINISTRADOR') {
  return usuario?.roles.includes(rol) ?? false
}
