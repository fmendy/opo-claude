import { BarChart3, BookOpenCheck, Building2, Home, Landmark, LogIn, LogOut, Monitor, Moon, Repeat, ShieldCheck, Shuffle, Sun, UserRound } from 'lucide-react'
import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router'
import { api } from '@/api/cliente'
import { tieneRol, useSesion } from '@/auth/sesion'
import { AvisosGenerales } from '@/componentes/AvisosGenerales'
import { Consentimiento } from '@/componentes/Consentimiento'
import { PiePagina } from '@/componentes/PiePagina'
import { Boton } from '@/componentes/ui/boton'
import { useCuenta } from '@/lib/cuenta'
import { aplicarTema, useTema, type Tema } from '@/lib/tema'
import { cn } from '@/lib/utils'

const SIGUIENTE_TEMA: Record<Tema, Tema> = { sistema: 'claro', claro: 'oscuro', oscuro: 'sistema' }

/** Estructura común: cabecera, navegación (inferior en móvil) y contenido. */
export function Layout() {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const { tema, cambiar } = useTema()
  const ubicacion = useLocation()
  const cuenta = useCuenta()
  // Con sesión, hasta aceptar la política vigente solo se ven esa política y los términos
  const pedirConsentimiento =
    usuario !== null && cuenta.data?.consentimientoPendiente === true && !['/privacidad', '/terminos'].includes(ubicacion.pathname)

  useEffect(() => {
    aplicarTema(tema)
    const consulta = window.matchMedia('(prefers-color-scheme: dark)')
    const alCambiar = () => aplicarTema(useTema.getState().tema)
    consulta.addEventListener('change', alCambiar)
    return () => consulta.removeEventListener('change', alCambiar)
  }, [tema])

  const enlaces = [
    { a: '/', icono: Home, texto: t('nav.inicio') },
    { a: '/oposiciones', icono: Landmark, texto: t('nav.oposiciones'), soloEscritorio: true },
    { a: '/practicar', icono: Shuffle, texto: t('nav.practicar') },
    { a: '/examenes', icono: BookOpenCheck, texto: t('nav.examenes') },
    ...(usuario ? [{ a: '/repaso', icono: Repeat, texto: t('nav.repaso') }] : []),
    { a: '/estadisticas', icono: BarChart3, texto: t('nav.estadisticas') },
    ...(tieneRol(usuario, 'EMPRESA') ? [{ a: '/empresa', icono: Building2, texto: t('nav.empresa') }] : []),
    ...(tieneRol(usuario, 'ADMINISTRADOR') ? [{ a: '/admin', icono: ShieldCheck, texto: t('nav.admin') }] : []),
  ]
  // En móvil la barra inferior no da para todo: las oposiciones se abren desde el pie y el inicio
  const enlacesMovil = enlaces.filter((e) => !('soloEscritorio' in e))
  const IconoTema = tema === 'oscuro' ? Moon : tema === 'claro' ? Sun : Monitor

  async function salir() {
    const { tokenRefresco, cerrar } = useSesion.getState()
    if (tokenRefresco) await api.POST('/api/v1/auth/salir', { body: { tokenRefresco } }).catch(() => undefined)
    cerrar()
  }

  return (
    <div className="flex min-h-dvh flex-col">
      <a href="#contenido" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded-full focus:bg-marca focus:px-4 focus:py-2 focus:text-marca-contraste">
        {t('app.saltarContenido')}
      </a>

      <header className="sticky top-0 z-30 border-b border-borde/70 bg-fondo/85 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-6xl items-center gap-2 px-4 lg:gap-4">
          <Link to="/" className="flex items-center gap-2 font-titulo text-xl font-extrabold">
            <span aria-hidden className="grid size-8 place-items-center rounded-xl bg-marca text-marca-contraste">
              O
            </span>
            {t('app.nombre')}
          </Link>

          <nav aria-label="Principal" className="ml-2 hidden gap-0.5 md:flex lg:ml-6 lg:gap-1">
            {enlaces.map(({ a, texto, ...resto }) => (
              <NavLink
                key={a}
                to={a}
                end={a === '/'}
                className={({ isActive }) =>
                  cn(
                    'whitespace-nowrap rounded-full px-3 py-2 text-sm font-semibold transition-colors xl:px-4',
                    // Por debajo de xl no cabe: las oposiciones se abren desde el pie
                    'soloEscritorio' in resto && 'hidden xl:block',
                    isActive ? 'bg-marca-suave text-texto' : 'text-texto-suave hover:text-texto',
                  )
                }
              >
                {texto}
              </NavLink>
            ))}
          </nav>

          <div className="ml-auto flex items-center gap-1">
            <Boton variante="fantasma" tamano="icono" onClick={() => cambiar(SIGUIENTE_TEMA[tema])} aria-label={`${t('nav.tema')} (${tema})`}>
              <IconoTema />
            </Boton>
            {usuario ? (
              <>
                <Boton variante="fantasma" tamano="sm" comoHijo>
                  <Link to="/cuenta">
                    <UserRound /> <span className="sr-only sm:not-sr-only md:sr-only">{usuario.nick}</span>
                  </Link>
                </Boton>
                <Boton variante="fantasma" tamano="icono" onClick={() => void salir()} aria-label={t('nav.salir')}>
                  <LogOut />
                </Boton>
              </>
            ) : (
              <Boton tamano="sm" comoHijo>
                <Link to="/entrar">
                  <LogIn /> {t('nav.entrar')}
                </Link>
              </Boton>
            )}
          </div>
        </div>
      </header>

      <main id="contenido" className="mx-auto w-full max-w-5xl flex-1 px-4 pb-6 pt-6 md:pb-10">
        <AvisosGenerales />
        {pedirConsentimiento ? <Consentimiento version={cuenta.data?.versionPolitica ?? ''} /> : <Outlet />}
        {/* Cada página nueva empieza arriba; volver atrás recupera la posición */}
        <ScrollRestoration />
      </main>

      <PiePagina />

      {/* Navegación inferior en móvil: pulgar primero. */}
      <nav aria-label="Principal móvil" className="fixed inset-x-0 bottom-0 z-30 border-t border-borde bg-superficie/95 pb-[env(safe-area-inset-bottom)] backdrop-blur md:hidden">
        <ul className="grid" style={{ gridTemplateColumns: `repeat(${enlacesMovil.length}, minmax(0, 1fr))` }}>
          {enlacesMovil.map(({ a, icono: Icono, texto }) => (
            <li key={a}>
              <NavLink
                to={a}
                end={a === '/'}
                className={({ isActive }) =>
                  cn('flex flex-col items-center gap-1 py-2.5 text-xs font-semibold', isActive ? 'text-marca' : 'text-texto-suave')
                }
              >
                <Icono className="size-6" aria-hidden />
                {texto}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
    </div>
  )
}
