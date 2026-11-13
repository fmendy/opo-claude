import { useQuery } from '@tanstack/react-query'
import { ArrowLeft } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { AccionesPersonales } from '@/componentes/AccionesPersonales'
import { Entrada, ErrorOperacion, Paginador } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'

type Filtro = 'TODAS' | 'MARCADAS' | 'NOTAS'
const FILTROS: Filtro[] = ['TODAS', 'MARCADAS', 'NOTAS']

/** Mis preguntas marcadas y con nota (plan §7.5), con búsqueda en el enunciado y en la nota. */
export function Guardadas() {
  const { t } = useTranslation()
  const [filtro, setFiltro] = useState<Filtro>('TODAS')
  const [texto, setTexto] = useState('')
  const [pagina, setPagina] = useState(0)
  const lista = useQuery({
    queryKey: ['guardadas', filtro, texto, pagina],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/guardadas', { params: { query: { filtro, texto: texto || undefined, pagina, tamano: 20 } } })),
  })

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <Link to="/repaso" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft className="size-4" /> {t('personal.volverRepaso')}
      </Link>
      <h1 className="text-3xl font-extrabold">{t('personal.titulo')}</h1>
      <div className="flex flex-wrap items-end gap-3">
        <div role="tablist" aria-label={t('personal.titulo')} className="flex gap-1 rounded-full bg-superficie-2 p-1">
          {FILTROS.map((f) => (
            <button
              key={f}
              type="button"
              role="tab"
              aria-selected={filtro === f}
              onClick={() => {
                setFiltro(f)
                setPagina(0)
              }}
              className={cn(
                'rounded-full px-4 py-2 text-sm font-semibold',
                filtro === f ? 'bg-superficie text-texto shadow-tarjeta' : 'text-texto-suave hover:text-texto',
              )}
            >
              {t(`personal.filtro_${f}`)}
            </button>
          ))}
        </div>
        <label className="min-w-0 flex-1 basis-56 text-sm font-semibold">
          {t('personal.buscar')}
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
      </div>

      {lista.isError && <ErrorOperacion error={lista.error} />}
      {lista.isPending ? (
        <div aria-busy="true" aria-label={t('comun.cargando')} className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : (lista.data?.contenido?.length ?? 0) === 0 ? (
        <Tarjeta className="text-texto-suave">{texto ? t('personal.sinResultados') : t('personal.vacio')}</Tarjeta>
      ) : (
        <ul className="space-y-3">
          {lista.data!.contenido!.map((g) => (
            <li key={g.preguntaId}>
              <Tarjeta className="space-y-3 p-4 sm:p-5">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <p className="min-w-0 flex-1 font-semibold leading-snug">{g.enunciado}</p>
                  {!g.visible && <Etiqueta className="bg-superficie-2">{t('personal.noDisponible')}</Etiqueta>}
                </div>
                <p className="text-xs text-texto-suave">
                  {g.fecha && new Date(g.fecha).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' })}
                </p>
                <AccionesPersonales preguntaId={g.preguntaId!} inicial={{ marcada: g.marcada, nota: g.nota }} />
              </Tarjeta>
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}
