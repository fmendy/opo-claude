import {
  BarChart3,
  BookMarked,
  BookOpenCheck,
  Building2,
  CalendarCheck,
  ChevronDown,
  Flame,
  GraduationCap,
  Home,
  Landmark,
  LogIn,
  LogOut,
  Menu,
  Monitor,
  Moon,
  NotebookPen,
  Repeat,
  ShieldCheck,
  Shuffle,
  Sun,
  Timer,
  UserRound,
  Users,
  type LucideIcon,
} from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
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

  // Lo que se estudia cada día, agrupado: en escritorio es un menú y en el móvil una hoja
  const estudiar: Enlace[] = [
    { a: '/repaso', icono: Repeat, texto: t('nav.repaso') },
    { a: '/plan', icono: CalendarCheck, texto: t('plan.titulo') },
    { a: '/estudio', icono: Timer, texto: t('estudio.titulo') },
    { a: '/repaso/errores', icono: NotebookPen, texto: t('cuaderno.titulo') },
    { a: '/repaso/guardadas', icono: BookMarked, texto: t('nav.guardadas') },
  ]
  const progreso: Enlace[] = [
    { a: '/estadisticas', icono: BarChart3, texto: t('nav.estadisticas') },
    { a: '/progreso', icono: Flame, texto: t('nav.rachaMedallas') },
  ]
  const roles: Enlace[] = [
    ...(tieneRol(usuario, 'EMPRESA') ? [{ a: '/empresa', icono: Building2, texto: t('nav.empresa') }] : []),
    ...(tieneRol(usuario, 'ADMINISTRADOR') ? [{ a: '/admin', icono: ShieldCheck, texto: t('nav.admin') }] : []),
  ]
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

          <nav aria-label="Principal" className="ml-2 hidden items-center gap-0.5 md:flex lg:ml-6 lg:gap-1">
            <EnlaceNav a="/" texto={t('nav.inicio')} />
            {/* Por debajo de xl no cabe: las oposiciones se abren desde el pie */}
            <EnlaceNav a="/oposiciones" texto={t('nav.oposiciones')} className="hidden xl:block" />
            <EnlaceNav a="/practicar" texto={t('nav.practicar')} />
            {usuario && <MenuNav texto={t('nav.estudiar')} enlaces={estudiar} />}
            <EnlaceNav a="/examenes" texto={t('nav.examenes')} />
            {usuario ? <MenuNav texto={t('nav.miProgreso')} enlaces={progreso} /> : <EnlaceNav a="/estadisticas" texto={t('nav.estadisticas')} />}
            {roles.map((e) => (
              <EnlaceNav key={e.a} a={e.a} texto={e.texto} />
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

      {/* Navegación inferior en móvil: pulgar primero. «Estudiar» y «Más» abren una hoja con sus enlaces. */}
      <BarraMovil
        usuario={usuario !== null}
        estudiar={estudiar}
        mas={[
          ...progreso,
          { a: '/oposiciones', icono: Landmark, texto: t('nav.oposiciones') },
          { a: '/mis-grupos', icono: Users, texto: t('nav.misGrupos') },
          { a: '/cuenta', icono: UserRound, texto: t('nav.cuenta') },
          ...roles,
        ]}
      />
    </div>
  )
}

interface Enlace {
  a: string
  icono: LucideIcon
  texto: string
}

function EnlaceNav({ a, texto, className }: { a: string; texto: string; className?: string }) {
  return (
    <NavLink
      to={a}
      end={a === '/'}
      className={({ isActive }) =>
        cn(
          'whitespace-nowrap rounded-full px-3 py-2 text-sm font-semibold transition-colors xl:px-4',
          className,
          isActive ? 'bg-marca-suave text-texto' : 'text-texto-suave hover:text-texto',
        )
      }
    >
      {texto}
    </NavLink>
  )
}

/** Se cierra al pulsar fuera, con Escape o al elegir un enlace. */
function useDesplegable() {
  const [abierto, setAbierto] = useState(false)
  const contenedor = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!abierto) return
    const fuera = (e: MouseEvent) => {
      if (contenedor.current && !contenedor.current.contains(e.target as Node)) setAbierto(false)
    }
    const escape = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setAbierto(false)
    }
    document.addEventListener('mousedown', fuera)
    document.addEventListener('keydown', escape)
    return () => {
      document.removeEventListener('mousedown', fuera)
      document.removeEventListener('keydown', escape)
    }
  }, [abierto])
  return { abierto, setAbierto, contenedor }
}

/** Menú de la cabecera que agrupa varios enlaces; se resalta si la página actual es uno de ellos. */
function MenuNav({ texto, enlaces }: { texto: string; enlaces: Enlace[] }) {
  const { abierto, setAbierto, contenedor } = useDesplegable()
  const id = useId()
  const ruta = useLocation().pathname
  const activo = enlaces.some((e) => ruta === e.a || ruta.startsWith(`${e.a}/`))
  return (
    <div ref={contenedor} className="relative">
      <button
        type="button"
        aria-expanded={abierto}
        aria-controls={id}
        onClick={() => setAbierto((v) => !v)}
        className={cn(
          'inline-flex items-center gap-1 whitespace-nowrap rounded-full px-3 py-2 text-sm font-semibold transition-colors xl:px-4',
          activo ? 'bg-marca-suave text-texto' : 'text-texto-suave hover:text-texto',
        )}
      >
        {texto}
        <ChevronDown aria-hidden className={cn('size-4 transition-transform', abierto && 'rotate-180')} />
      </button>
      {abierto && (
        <ul id={id} className="absolute left-0 top-full z-40 mt-2 min-w-56 rounded-2xl border border-borde bg-superficie p-1.5 shadow-lg">
          {enlaces.map(({ a, icono: Icono, texto: t }) => (
            <li key={a}>
              <NavLink
                to={a}
                end
                onClick={() => setAbierto(false)}
                className={({ isActive }) =>
                  cn('flex items-center gap-3 rounded-xl px-3 py-2 text-sm font-semibold', isActive ? 'bg-marca-suave' : 'hover:bg-superficie-2')
                }
              >
                <Icono aria-hidden className="size-4 text-marca" /> {t}
              </NavLink>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** Barra inferior del móvil: cinco botones como mucho; «Estudiar» y «Más» abren una hoja. */
function BarraMovil({ usuario, estudiar, mas }: { usuario: boolean; estudiar: Enlace[]; mas: Enlace[] }) {
  const { t } = useTranslation()
  const { abierto, setAbierto, contenedor } = useDesplegable()
  const [hoja, setHoja] = useState<'estudiar' | 'mas'>('estudiar')
  const ruta = useLocation().pathname
  const enHoja = (lista: Enlace[]) => lista.some((e) => ruta === e.a || ruta.startsWith(`${e.a}/`))
  const claseBoton = (activo: boolean) =>
    cn('flex w-full flex-col items-center gap-1 py-2.5 text-xs font-semibold', activo ? 'text-marca' : 'text-texto-suave')
  const directo = (a: string, Icono: LucideIcon, texto: string) => (
    <li key={a}>
      <NavLink to={a} end={a === '/'} onClick={() => setAbierto(false)} className={({ isActive }) => claseBoton(isActive)}>
        <Icono className="size-6" aria-hidden />
        {texto}
      </NavLink>
    </li>
  )
  const conHoja = (cual: 'estudiar' | 'mas', Icono: LucideIcon, texto: string, lista: Enlace[]) => (
    <li key={cual}>
      <button
        type="button"
        aria-expanded={abierto && hoja === cual}
        onClick={() => {
          setHoja(cual)
          setAbierto(!(abierto && hoja === cual))
        }}
        className={claseBoton(enHoja(lista) || (abierto && hoja === cual))}
      >
        <Icono className="size-6" aria-hidden />
        {texto}
      </button>
    </li>
  )
  const lista = hoja === 'estudiar' ? estudiar : mas
  return (
    <div ref={contenedor} className="md:hidden">
      {abierto && (
        <div className="fixed inset-x-0 bottom-[calc(4.25rem+env(safe-area-inset-bottom))] z-30 px-3">
          <ul aria-label={hoja === 'estudiar' ? t('nav.estudiar') : t('nav.mas')} className="grid grid-cols-2 gap-1 rounded-2xl border border-borde bg-superficie p-2 shadow-lg">
            {lista.map(({ a, icono: Icono, texto }) => (
              <li key={a}>
                <NavLink
                  to={a}
                  end
                  onClick={() => setAbierto(false)}
                  className={({ isActive }) =>
                    cn('flex items-center gap-2 rounded-xl px-3 py-3 text-sm font-semibold', isActive ? 'bg-marca-suave' : 'hover:bg-superficie-2')
                  }
                >
                  <Icono aria-hidden className="size-5 text-marca" /> {texto}
                </NavLink>
              </li>
            ))}
          </ul>
        </div>
      )}
      <nav aria-label="Principal móvil" className="fixed inset-x-0 bottom-0 z-30 border-t border-borde bg-superficie/95 pb-[env(safe-area-inset-bottom)] backdrop-blur">
        <ul className={cn('grid', usuario ? 'grid-cols-5' : 'grid-cols-4')}>
          {directo('/', Home, t('nav.inicio'))}
          {!usuario && directo('/oposiciones', Landmark, t('nav.oposiciones'))}
          {directo('/practicar', Shuffle, t('nav.practicar'))}
          {usuario && conHoja('estudiar', GraduationCap, t('nav.estudiar'), estudiar)}
          {directo('/examenes', BookOpenCheck, t('nav.examenes'))}
          {usuario && conHoja('mas', Menu, t('nav.mas'), mas)}
        </ul>
      </nav>
    </div>
  )
}
