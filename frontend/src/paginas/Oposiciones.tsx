import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, BookOpenCheck, CalendarDays, CalendarPlus, ExternalLink, FileText, Layers, Search, Shuffle, Tags } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { useCatalogo } from '@/lib/catalogos'
import { BotonMiOposicion } from '@/componentes/MisOposiciones'
import { EtiquetaPlazo } from '@/componentes/EtiquetaPlazo'
import { POCAS_PREGUNTAS } from '@/lib/misOposiciones'

type Convocatoria = components['schemas']['ConvocatoriaDto']
type TemaFicha = components['schemas']['TemaFicha']
const fecha = (iso?: string | null) => (iso ? new Date(`${iso}T00:00:00`).toLocaleDateString('es-ES', { dateStyle: 'long' }) : null)

/** Catálogo público de oposiciones, con búsqueda por nombre y filtros por nivel y categoría. */
export function CatalogoOposiciones() {
  const { t } = useTranslation()
  const [parametros, setParametros] = useSearchParams()
  const texto = parametros.get('texto') ?? ''
  const nivel = parametros.get('nivel') ?? ''
  const categoriaId = Number(parametros.get('categoria')) || undefined
  // El texto se escribe en local y se aplica al dejar de escribir (o al enviar)
  const [borrador, setBorrador] = useState(texto)
  const niveles = useCatalogo('nivel-oposicion')
  const categorias = useQuery({
    queryKey: ['categorias', 'globales'],
    queryFn: async () => exigir(await api.GET('/api/v1/categorias')),
  })
  const lista = useQuery({
    queryKey: ['oposiciones', 'catalogo', texto, nivel, categoriaId],
    queryFn: async () =>
      exigir(
        await api.GET('/api/v1/oposiciones/catalogo', {
          params: { query: { texto: texto || undefined, nivel: nivel || undefined, categoriaId } },
        }),
      ),
  })

  function cambiar(clave: string, valor: string) {
    const nuevos = new URLSearchParams(parametros)
    if (valor) nuevos.set(clave, valor)
    else nuevos.delete(clave)
    setParametros(nuevos, { replace: true })
  }

  return (
    <div className="space-y-5">
      <div className="space-y-1">
        <h1 className="text-3xl font-extrabold">{t('oposiciones.titulo')}</h1>
        <p className="text-texto-suave">{t('oposiciones.explicacion')}</p>
      </div>
      <form
        role="search"
        className="grid gap-3 sm:grid-cols-[2fr_1fr_1fr]"
        onSubmit={(e) => {
          e.preventDefault()
          cambiar('texto', borrador.trim())
        }}
      >
        <Campo etiqueta={t('oposiciones.buscar')}>
          <div className="relative">
            <Search aria-hidden className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-texto-suave" />
            <Entrada
              type="search"
              className="pl-9"
              value={borrador}
              placeholder={t('oposiciones.buscarAyuda')}
              onChange={(e) => setBorrador(e.target.value)}
              onBlur={() => cambiar('texto', borrador.trim())}
            />
          </div>
        </Campo>
        <Campo etiqueta={t('oposiciones.nivel')}>
          <Selector value={nivel} onChange={(e) => cambiar('nivel', e.target.value)}>
            <option value="">{t('oposiciones.todos')}</option>
            {(niveles.data ?? []).map((n) => (
              <option key={n.codigo} value={n.codigo}>
                {n.nombre}
              </option>
            ))}
          </Selector>
        </Campo>
        <Campo etiqueta={t('oposiciones.categoria')}>
          <Selector value={categoriaId ?? ''} onChange={(e) => cambiar('categoria', e.target.value)}>
            <option value="">{t('oposiciones.todas')}</option>
            {(categorias.data ?? []).map((c) => (
              <option key={c.id} value={c.id}>
                {c.nombre}
              </option>
            ))}
          </Selector>
        </Campo>
      </form>
      <ErrorOperacion error={lista.error} />
      {lista.isPending ? (
        <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : lista.data?.length === 0 ? (
        <Tarjeta>{t('oposiciones.vacio')}</Tarjeta>
      ) : (
        <ul className="grid gap-3 sm:grid-cols-2" aria-label={t('oposiciones.titulo')}>
          {lista.data?.map((o) => (
            <li key={o.id}>
              <Link
                to={`/oposiciones/${o.id}`}
                className="flex h-full flex-col gap-2 rounded-tarjeta border border-borde bg-superficie p-4 shadow-tarjeta hover:border-marca/50"
              >
                <span className="flex items-start justify-between gap-2">
                  <span className="font-bold">{o.titulo}</span>
                  <Etiqueta title={o.nivelNombre}>{o.nivel}</Etiqueta>
                </span>
                {o.descripcion && <span className="line-clamp-2 text-sm text-texto-suave">{o.descripcion}</span>}
                <span className="mt-auto flex flex-wrap gap-x-4 gap-y-1 text-xs text-texto-suave">
                  <span>{t('oposiciones.preguntasN', { count: o.preguntas })}</span>
                  <span>{t('oposiciones.convocatoriasN', { count: o.convocatorias })}</span>
                  {(o.examenes ?? 0) > 0 && <span>{t('oposiciones.examenesN', { count: o.examenes })}</span>}
                  {o.ultimaConvocatoria && <span>{t('oposiciones.ultima', { fecha: fecha(o.ultimaConvocatoria) })}</span>}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** Ficha de una oposición: ediciones con sus datos y enlaces, temario, categorías y exámenes. */
export function FichaOposicion() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const ficha = useQuery({
    queryKey: ['oposiciones', 'ficha', id],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones/{id}/ficha', { params: { path: { id } } })),
  })
  if (ficha.isPending) return <div aria-busy="true" className="h-64 animate-pulse rounded-tarjeta bg-superficie-2" />
  if (ficha.isError) return <ErrorOperacion error={ficha.error} />
  const f = ficha.data
  const o = f.oposicion!
  const convocatorias = f.convocatorias ?? []
  const examenes = f.examenes ?? []
  const temas = f.temas ?? []
  const categorias = f.categorias ?? []
  return (
    <div className="space-y-6">
      <Link to="/oposiciones" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft className="size-4" /> {t('oposiciones.volver')}
      </Link>
      <header className="space-y-2">
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="text-3xl font-extrabold">{o.titulo}</h1>
          <Etiqueta>{o.nivelNombre ?? o.nivel}</Etiqueta>
        </div>
        {o.descripcion && <p className="whitespace-pre-line text-texto-suave">{o.descripcion}</p>}
        <div className="flex flex-wrap gap-2 pt-1">
          <Boton comoHijo>
            <Link to={`/practicar?oposicionId=${o.id}`}>
              <Shuffle /> {t('oposiciones.practicar', { count: f.preguntas })}
            </Link>
          </Boton>
          <BotonMiOposicion oposicionId={o.id!} />
          {examenes.length > 0 && (
            <Boton variante="secundario" comoHijo>
              <a href="#examenes">
                <BookOpenCheck /> {t('oposiciones.examenesN', { count: examenes.length })}
              </a>
            </Boton>
          )}
        </div>
      </header>

      <section aria-labelledby="ediciones" className="space-y-3">
        <h2 id="ediciones" className="flex items-center gap-2 text-xl font-bold">
          <CalendarDays aria-hidden className="size-5 text-marca" /> {t('oposiciones.ediciones')}
        </h2>
        {convocatorias.length === 0 ? (
          <Tarjeta>{t('oposiciones.sinEdiciones')}</Tarjeta>
        ) : (
          <ul className="space-y-3">
            {convocatorias.map((c) => (
              <li key={c.id}>
                <Edicion convocatoria={c} oposicionId={o.id!} temas={temas} />
              </li>
            ))}
          </ul>
        )}
      </section>

      <section id="examenes" aria-labelledby="titulo-examenes" className="space-y-3">
        <h2 id="titulo-examenes" className="flex items-center gap-2 text-xl font-bold">
          <FileText aria-hidden className="size-5 text-marca" /> {t('oposiciones.examenes')}
        </h2>
        {examenes.length === 0 ? (
          <Tarjeta>{t('oposiciones.sinExamenes')}</Tarjeta>
        ) : (
          <ul className="grid gap-3 sm:grid-cols-2">
            {examenes.map((e) => (
              <li key={e.id}>
                <Link
                  to={`/examenes/oficiales/${e.id}`}
                  className="flex h-full flex-col gap-1 rounded-tarjeta border border-borde bg-superficie p-4 shadow-tarjeta hover:border-marca/50"
                >
                  <span className="font-bold">{e.titulo}</span>
                  <span className="text-sm text-texto-suave">{e.convocatoriaTitulo}</span>
                  <span className="text-xs text-texto-suave">
                    {[fecha(e.fecha), t('oposiciones.preguntasN', { count: e.numPreguntas }), e.duracionMinutos ? t('oposiciones.minutos', { n: e.duracionMinutos }) : null]
                      .filter(Boolean)
                      .join(' · ')}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </section>

      <div className="grid gap-6 lg:grid-cols-[3fr_2fr]">
        <section aria-labelledby="temario" className="space-y-3">
          <h2 id="temario" className="flex items-center gap-2 text-xl font-bold">
            <Layers aria-hidden className="size-5 text-marca" /> {t('oposiciones.temario')}
          </h2>
          {temas.length > 0 && <Cobertura temas={temas} />}
          {temas.length === 0 ? (
            <Tarjeta>{t('oposiciones.sinTemario')}</Tarjeta>
          ) : (
            <Tarjeta className="p-0 sm:p-0">
              <ol className="divide-y divide-borde">
                {temas.map((tema, i) => (
                  <li key={tema.id} className="flex items-start gap-3 px-4 py-2.5">
                    <span className="w-6 shrink-0 text-right font-semibold text-texto-suave">{i + 1}.</span>
                    <span className="min-w-0 flex-1">
                      <span className="block">{tema.titulo}</span>
                      {tema.descripcion && <span className="block text-xs text-texto-suave">{tema.descripcion}</span>}
                    </span>
                    {(tema.preguntas ?? 0) > 0 ? (
                      <span className="flex shrink-0 flex-col items-end gap-0.5">
                        <Link to={`/practicar?oposicionId=${o.id}&temaId=${tema.id}`} className="text-xs font-semibold text-marca underline">
                          {t('oposiciones.preguntasN', { count: tema.preguntas })}
                        </Link>
                        {(tema.preguntas ?? 0) < POCAS_PREGUNTAS && <span className="text-xs text-texto-suave">{t('oposiciones.pocas')}</span>}
                      </span>
                    ) : (
                      <Etiqueta className="shrink-0 bg-acento/15">{t('oposiciones.sinPreguntas')}</Etiqueta>
                    )}
                  </li>
                ))}
              </ol>
            </Tarjeta>
          )}
        </section>

        <section aria-labelledby="categorias" className="space-y-3">
          <h2 id="categorias" className="flex items-center gap-2 text-xl font-bold">
            <Tags aria-hidden className="size-5 text-marca" /> {t('oposiciones.categorias')}
          </h2>
          {categorias.length === 0 ? (
            <Tarjeta>{t('oposiciones.sinCategorias')}</Tarjeta>
          ) : (
            <ul className="flex flex-wrap gap-2">
              {categorias.map((c) => (
                <li key={c.id}>
                  <Link
                    to={`/practicar?oposicionId=${o.id}&categoriaId=${c.id}`}
                    className="inline-flex items-center gap-1.5 rounded-full border border-borde bg-superficie px-3 py-1 text-sm hover:border-marca/50"
                  >
                    {c.nombre} <span className="text-xs text-texto-suave">{c.preguntas}</span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  )
}

/** Cuántos temas tienen preguntas para practicar: avisa de los que aún no tienen o tienen pocas. */
function Cobertura({ temas }: { temas: TemaFicha[] }) {
  const { t } = useTranslation()
  const con = temas.filter((x) => (x.preguntas ?? 0) > 0).length
  const pocas = temas.filter((x) => (x.preguntas ?? 0) > 0 && (x.preguntas ?? 0) < POCAS_PREGUNTAS).length
  const porcentaje = Math.round((con / temas.length) * 100)
  return (
    <div className="space-y-1 text-sm">
      <p>
        {t('oposiciones.cobertura', { con, total: temas.length })}
        {pocas > 0 && <span className="text-texto-suave"> {t('oposiciones.coberturaPocas', { count: pocas })}</span>}
      </p>
      <div
        role="progressbar"
        aria-label={t('oposiciones.coberturaEtiqueta')}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={porcentaje}
        className="h-2 overflow-hidden rounded-full bg-superficie-2"
      >
        <div className="h-full rounded-full bg-marca" style={{ width: `${porcentaje}%` }} />
      </div>
    </div>
  )
}

function Edicion({ convocatoria: c, oposicionId, temas }: { convocatoria: Convocatoria; oposicionId: number; temas: TemaFicha[] }) {
  const { t } = useTranslation()
  const enlaces = [...(c.enlaceBoe ? [{ titulo: t('oposiciones.enlaceBoe'), url: c.enlaceBoe, tipoNombre: 'BOE' }] : []), ...(c.enlaces ?? [])]
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <h3 className="font-bold">{c.titulo}</h3>
        {c.promocionInterna && <Etiqueta>{t('admin.promocionInterna')}</Etiqueta>}
      </div>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        <EtiquetaPlazo inicio={c.inicioSolicitud} fin={c.finSolicitud} />
        {(c.inicioSolicitud || c.finSolicitud) && (
          <a
            href={`/api/v1/convocatorias/${c.id}/calendario`}
            download={`plazo-convocatoria-${c.id}.ics`}
            title={t('oposiciones.calendarioAyuda')}
            className="inline-flex items-center gap-1 text-xs font-semibold text-marca underline"
          >
            <CalendarPlus aria-hidden className="size-3.5" /> {t('oposiciones.calendario')}
          </a>
        )}
      </div>
      <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
        {c.fechaConvocatoria && (
          <>
            <dt className="text-texto-suave">{t('oposiciones.fecha')}</dt>
            <dd>{fecha(c.fechaConvocatoria)}</dd>
          </>
        )}
        {c.plazasConvocadas != null && (
          <>
            <dt className="text-texto-suave">{t('admin.plazas')}</dt>
            <dd>
              {c.plazasConvocadas}
              {c.plazasDiscapacidad ? ` (${t('oposiciones.reservaDiscapacidad', { n: c.plazasDiscapacidad })})` : ''}
            </dd>
          </>
        )}
        {(c.datos ?? []).map((d) => (
          <div key={`${d.tipo}-${d.valor}`} className="contents">
            <dt className="text-texto-suave">{d.tipoNombre}</dt>
            <dd className="whitespace-pre-line">{d.valor}</dd>
          </div>
        ))}
      </dl>
      {(c.programa ?? []).length > 0 && <ProgramaOficial programa={c.programa ?? []} oposicionId={oposicionId} temas={temas} />}
      {enlaces.length > 0 && (
        <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm" aria-label={t('oposiciones.enlaces')}>
          {enlaces.map((e) => (
            <li key={e.url}>
              <a href={e.url} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-1 font-semibold text-marca underline">
                {e.titulo} <ExternalLink aria-hidden className="size-3.5" />
                <span className="sr-only"> ({t('oposiciones.ventanaNueva')})</span>
              </a>
            </li>
          ))}
        </ul>
      )}
    </Tarjeta>
  )
}

/** Programa oficial de la convocatoria tal como se publica, agrupado por bloques (plegado). */
function ProgramaOficial({
  programa,
  oposicionId,
  temas,
}: {
  programa: NonNullable<Convocatoria['programa']>
  oposicionId: number
  temas: TemaFicha[]
}) {
  const { t } = useTranslation()
  // Número de cada tema en el temario base (su posición) y sus preguntas, para enlazar la práctica
  const base = new Map(temas.map((x, i) => [x.id!, { numero: i + 1, titulo: x.titulo ?? '', preguntas: x.preguntas ?? 0 }]))
  const bloques: { bloque: string | undefined; temas: typeof programa }[] = []
  for (const tema of programa) {
    const ultimo = bloques.at(-1)
    if (ultimo && ultimo.bloque === (tema.bloque ?? undefined)) ultimo.temas.push(tema)
    else bloques.push({ bloque: tema.bloque ?? undefined, temas: [tema] })
  }
  return (
    <details className="text-sm">
      <summary className="cursor-pointer font-semibold text-marca">{t('oposiciones.programaOficial', { count: programa.length })}</summary>
      <p className="mt-2 text-texto-suave">{t('oposiciones.programaOficialAyuda')}</p>
      {bloques.map((b, i) => (
        <div key={`${b.bloque ?? ''}-${i}`} className="mt-2">
          {b.bloque && <h4 className="font-semibold">{b.bloque}</h4>}
          <ol className="mt-1 space-y-1">
            {b.temas.map((tema) => (
              <li key={`${b.bloque ?? ''}-${tema.numero}`} className="flex gap-2">
                <span className="shrink-0 font-semibold tabular-nums">{tema.numero}.</span>
                <span className="min-w-0">
                  <span className="block">{tema.titulo}</span>
                  <CubiertoPor temaIds={tema.temaIds ?? []} base={base} oposicionId={oposicionId} />
                </span>
              </li>
            ))}
          </ol>
        </div>
      ))}
    </details>
  )
}

/** Temas del temario base que cubren un tema del programa oficial, con enlace a practicarlos juntos. */
function CubiertoPor({
  temaIds,
  base,
  oposicionId,
}: {
  temaIds: number[]
  base: Map<number, { numero: number; titulo: string; preguntas: number }>
  oposicionId: number
}) {
  const { t } = useTranslation()
  const cubiertos = temaIds
    .map((id) => ({ id, ...base.get(id) }))
    .filter((x): x is { id: number; numero: number; titulo: string; preguntas: number } => x.numero !== undefined)
    .sort((a, b) => a.numero - b.numero)
  if (cubiertos.length === 0) return null
  const preguntas = cubiertos.reduce((n, x) => n + x.preguntas, 0)
  const enlace = `/practicar?oposicionId=${oposicionId}${cubiertos.map((x) => `&temaId=${x.id}`).join('')}`
  return (
    <span className="mt-0.5 flex flex-wrap items-baseline gap-x-2 text-xs text-texto-suave">
      <span>
        {t('oposiciones.cubiertoPor', { count: cubiertos.length })}{' '}
        {cubiertos.map((x, i) => (
          <span key={x.id} title={x.titulo}>
            {i > 0 && ', '}
            {x.numero}
          </span>
        ))}
      </span>
      {preguntas > 0 && (
        <Link to={enlace} className="font-semibold text-marca underline">
          {t('oposiciones.practicarProgramaN', { count: preguntas })}
        </Link>
      )}
    </span>
  )
}
