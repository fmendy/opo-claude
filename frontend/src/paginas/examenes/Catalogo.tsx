import { useQuery } from '@tanstack/react-query'
import { ArrowRight, Clock, FileText, Plus, Shuffle } from 'lucide-react'
import { type ReactNode, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { Boton } from '@/componentes/ui/boton'
import { Entrada, ErrorOperacion, Paginador, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { MisIntentos } from '@/componentes/examen/MisIntentos'
import { useMisOposiciones } from '@/lib/misOposiciones'
import { cn } from '@/lib/utils'

type Vista = 'oficiales' | 'plantillas' | 'intentos' | 'mias'

/** Catálogo de exámenes (plan §7.2): oficiales, plantillas públicas y, con sesión, lo propio. */
export function Catalogo() {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const [parametros, setParametros] = useSearchParams()
  const vistas: Vista[] = usuario ? ['oficiales', 'plantillas', 'intentos', 'mias'] : ['oficiales', 'plantillas']
  const pedida = parametros.get('vista') as Vista | null
  const vista: Vista = pedida && vistas.includes(pedida) ? pedida : 'oficiales'

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-3xl font-extrabold">{t('examenes.titulo')}</h1>
          <p className="text-texto-suave">{t('examenes.subtitulo')}</p>
        </div>
        {usuario && (
          <Boton comoHijo>
            <Link to="/examenes/crear">
              <Shuffle /> {t('examenes.crearAleatorio')}
            </Link>
          </Boton>
        )}
      </div>

      <div role="tablist" aria-label={t('examenes.titulo')} className="flex gap-1 overflow-x-auto rounded-full bg-superficie-2 p-1">
        {vistas.map((v) => (
          <button
            key={v}
            role="tab"
            type="button"
            aria-selected={vista === v}
            onClick={() => setParametros(v === 'oficiales' ? {} : { vista: v }, { replace: true })}
            className={cn(
              'whitespace-nowrap rounded-full px-4 py-2 text-sm font-semibold transition-colors',
              vista === v ? 'bg-superficie text-texto shadow-tarjeta' : 'text-texto-suave hover:text-texto',
            )}
          >
            {t(`examenes.vista_${v}`)}
          </button>
        ))}
      </div>

      <div role="tabpanel">
        {vista === 'oficiales' && <Oficiales />}
        {vista === 'plantillas' && <Plantillas />}
        {vista === 'intentos' && <MisIntentos />}
        {vista === 'mias' && <MisPlantillas />}
      </div>
    </div>
  )
}

function Oficiales() {
  const { t } = useTranslation()
  const [parametros] = useSearchParams()
  // «mias» filtra por las oposiciones del usuario; es lo que se ve por defecto si las ha elegido
  const [elegido, setElegido] = useState<number | 'mias' | null | undefined>(() => Number(parametros.get('oposicionId')) || undefined)
  const mias = useMisOposiciones().data ?? []
  const idsMias = new Set(mias.map((o) => o.id!))
  const filtro = elegido === undefined ? (mias.length > 0 ? 'mias' : null) : elegido
  const oposicionId = typeof filtro === 'number' ? filtro : null
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const examenes = useQuery({
    queryKey: ['examenes-oficiales', oposicionId],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/examenes/oficiales', { params: { query: { oposicionId: oposicionId ?? undefined } } })),
  })
  const visibles = (examenes.data ?? []).filter((e) => filtro !== 'mias' || idsMias.has(e.oposicionId!))
  return (
    <div className="space-y-4">
      <label className="block max-w-md text-sm font-semibold">
        {t('practicar.oposicion')}
        <Selector
          className="mt-1"
          value={filtro ?? ''}
          onChange={(e) => setElegido(e.target.value === 'mias' ? 'mias' : e.target.value ? Number(e.target.value) : null)}
        >
          <option value="">{t('practicar.todas')}</option>
          {mias.length > 0 && <option value="mias">{t('misOposiciones.soloMias')}</option>}
          {oposiciones.data?.contenido?.map((o) => (
            <option key={o.id} value={o.id}>
              {o.titulo}
            </option>
          ))}
        </Selector>
      </label>
      {examenes.isError && <ErrorOperacion error={examenes.error} />}
      {examenes.isPending ? (
        <Esqueleto />
      ) : visibles.length ? (
        <ul className="grid gap-4 sm:grid-cols-2">
          {visibles.map((e) => (
            <li key={e.id}>
              <TarjetaEnlace a={`/examenes/oficiales/${e.id}`}>
                <Etiqueta>{e.oposicionTitulo}</Etiqueta>
                <h2 className="mt-2 text-lg font-bold">{e.titulo}</h2>
                <p className="mt-1 text-sm text-texto-suave">{e.convocatoriaTitulo}</p>
                <Datos preguntas={e.numPreguntas} minutos={e.duracionMinutos} fecha={e.fecha} />
              </TarjetaEnlace>
            </li>
          ))}
        </ul>
      ) : (
        examenes.data && <Tarjeta className="text-texto-suave">{t('examenes.sinOficiales')}</Tarjeta>
      )}
    </div>
  )
}

function Plantillas() {
  const { t } = useTranslation()
  const [texto, setTexto] = useState('')
  const [pagina, setPagina] = useState(0)
  const plantillas = useQuery({
    queryKey: ['plantillas', 'publicas', texto, pagina],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/plantillas', { params: { query: { texto: texto || undefined, pagina, tamano: 20 } } })),
  })
  return (
    <div className="space-y-4">
      <label className="block max-w-md text-sm font-semibold">
        {t('examenes.buscar')}
        <Entrada
          type="search"
          className="mt-1"
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value)
            setPagina(0)
          }}
        />
      </label>
      {plantillas.isError && <ErrorOperacion error={plantillas.error} />}
      {plantillas.isPending ? (
        <Esqueleto />
      ) : plantillas.data?.contenido?.length ? (
        <ListaPlantillas plantillas={plantillas.data.contenido} />
      ) : (
        plantillas.data && <Tarjeta className="text-texto-suave">{t('examenes.sinPlantillas')}</Tarjeta>
      )}
      <Paginador pagina={pagina} totalPaginas={plantillas.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function MisPlantillas() {
  const { t } = useTranslation()
  const [pagina, setPagina] = useState(0)
  const plantillas = useQuery({
    queryKey: ['plantillas', 'mias', pagina],
    queryFn: async () => exigir(await api.GET('/api/v1/plantillas/mias', { params: { query: { pagina, tamano: 20 } } })),
  })
  return (
    <div className="space-y-4">
      <Boton variante="secundario" comoHijo>
        <Link to="/examenes/plantillas/nueva">
          <Plus /> {t('examenes.nuevaPlantilla')}
        </Link>
      </Boton>
      {plantillas.isError && <ErrorOperacion error={plantillas.error} />}
      {plantillas.isPending ? (
        <Esqueleto />
      ) : plantillas.data?.contenido?.length ? (
        <ListaPlantillas plantillas={plantillas.data.contenido} />
      ) : (
        plantillas.data && <Tarjeta className="text-texto-suave">{t('examenes.sinMisPlantillas')}</Tarjeta>
      )}
      <Paginador pagina={pagina} totalPaginas={plantillas.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function ListaPlantillas({ plantillas }: { plantillas: { id?: number; titulo?: string; aleatoria?: boolean; visibilidad?: string; numPreguntas?: number; duracionMinutos?: number; propia?: boolean }[] }) {
  const { t } = useTranslation()
  return (
    <ul className="grid gap-4 sm:grid-cols-2">
      {plantillas.map((p) => (
        <li key={p.id}>
          <TarjetaEnlace a={`/examenes/plantillas/${p.id}`}>
            <div className="flex flex-wrap gap-1.5">
              <Etiqueta>{p.aleatoria ? t('examenes.aleatoria') : t('examenes.fija')}</Etiqueta>
              {p.propia && <Etiqueta className="bg-acento/20">{p.visibilidad === 'PUBLICA' ? t('examenes.publica') : t('examenes.privada')}</Etiqueta>}
            </div>
            <h2 className="mt-2 text-lg font-bold">{p.titulo}</h2>
            <Datos preguntas={p.numPreguntas} minutos={p.duracionMinutos} />
          </TarjetaEnlace>
        </li>
      ))}
    </ul>
  )
}

function TarjetaEnlace({ a, children }: { a: string; children: ReactNode }) {
  return (
    <Link to={a} className="group block h-full">
      <Tarjeta className="flex h-full items-start justify-between gap-4 transition-transform group-hover:-translate-y-0.5">
        <div className="min-w-0">{children}</div>
        <ArrowRight aria-hidden className="mt-1 shrink-0 text-texto-suave transition-transform group-hover:translate-x-1" />
      </Tarjeta>
    </Link>
  )
}

function Datos({ preguntas, minutos, fecha }: { preguntas?: number; minutos?: number; fecha?: string }) {
  const { t } = useTranslation()
  return (
    <p className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-sm text-texto-suave">
      <span className="inline-flex items-center gap-1">
        <FileText aria-hidden className="size-4" /> {t('examenes.numPreguntas', { count: preguntas ?? 0 })}
      </span>
      {minutos && (
        <span className="inline-flex items-center gap-1">
          <Clock aria-hidden className="size-4" /> {t('examenes.minutos', { count: minutos })}
        </span>
      )}
      {fecha && <span>{new Date(fecha).toLocaleDateString('es-ES')}</span>}
    </p>
  )
}

function Esqueleto() {
  const { t } = useTranslation()
  return (
    <div className="grid gap-4 sm:grid-cols-2" aria-busy="true" aria-label={t('comun.cargando')}>
      {[0, 1].map((i) => (
        <div key={i} className="h-32 animate-pulse rounded-tarjeta bg-superficie-2" />
      ))}
    </div>
  )
}
