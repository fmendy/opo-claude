import { create } from 'zustand'
import { persist } from 'zustand/middleware'

export type Tema = 'claro' | 'oscuro' | 'sistema'

interface EstadoTema {
  tema: Tema
  cambiar: (tema: Tema) => void
}

/** Preferencia de tema del usuario; "sistema" sigue al sistema operativo. */
export const useTema = create<EstadoTema>()(
  persist((set) => ({ tema: 'sistema', cambiar: (tema) => set({ tema }) }), { name: 'opo-tema' }),
)

/** Aplica la clase .dark al documento según la preferencia y el sistema. */
export function aplicarTema(tema: Tema) {
  const oscuro = tema === 'oscuro' || (tema === 'sistema' && window.matchMedia('(prefers-color-scheme: dark)').matches)
  document.documentElement.classList.toggle('dark', oscuro)
}
