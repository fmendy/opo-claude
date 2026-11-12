import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { restaurarSesion } from '@/api/cliente'
import { App } from '@/app/App'
import { aplicarTema, useTema } from '@/lib/tema'
import '@/i18n'
import './index.css'

aplicarTema(useTema.getState().tema)

// Recuperar la sesión antes de pintar evita un parpadeo de "Entrar".
void restaurarSesion().finally(() => {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <App />
    </StrictMode>,
  )
})
