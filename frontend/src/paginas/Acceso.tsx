import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { Tarjeta } from '@/componentes/ui/tarjeta'

/** Canjea el enlace de un solo uso (?token=) que envía el bot o el backend. */
export function Acceso() {
  const { t } = useTranslation()
  const [params] = useSearchParams()
  const navegar = useNavigate()
  const iniciar = useSesion((s) => s.iniciar)
  const [falloCanje, setFalloCanje] = useState(false)
  // El enlace solo se puede canjear una vez: evitar el doble efecto de StrictMode.
  const canjeado = useRef(false)
  const token = params.get('token')
  // replaceState no cambia los parámetros del enrutador, así que `token` sigue disponible.
  const fallo = falloCanje || !token

  useEffect(() => {
    if (canjeado.current || !token) return
    canjeado.current = true
    // Quitar el token de la barra de direcciones y del historial.
    window.history.replaceState(null, '', '/acceso')
    void (async () => {
      try {
        const par = exigir(await api.POST('/api/v1/auth/enlace/canjear', { body: { token } }))
        iniciar(par.tokenAcceso!, par.tokenRefresco!)
        void navegar('/', { replace: true })
      } catch {
        setFalloCanje(true)
      }
    })()
  }, [token, iniciar, navegar])

  return (
    <Tarjeta className="mx-auto max-w-md text-center" aria-live="polite">
      {fallo ? (
        <>
          <p className="text-fallo">{t('acceso.enlaceInvalido')}</p>
          <Link to="/entrar" className="mt-4 inline-block font-semibold text-marca underline">
            {t('nav.entrar')}
          </Link>
        </>
      ) : (
        <p>{t('acceso.canjeando')}</p>
      )}
    </Tarjeta>
  )
}
