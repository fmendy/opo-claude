import { useMutation, useQuery } from '@tanstack/react-query'
import { Shuffle, SlidersHorizontal } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { api, exigir, ErrorApi } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { useSesion } from '@/auth/sesion'
import { AccionesPersonales } from '@/componentes/AccionesPersonales'
import { FormularioReporte } from '@/componentes/FormularioReporte'
import { TarjetaPregunta, type Correccion } from '@/componentes/TarjetaPregunta'
import { Boton } from '@/componentes/ui/boton'
import { ListaSeleccion } from '@/componentes/ListaSeleccion'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { useMisOposiciones } from '@/lib/misOposiciones'
import { aCorreccion } from '@/lib/repaso'

type PreguntaPractica = components['schemas']['PreguntaPractica']

interface Filtros {
  oposicionId: number | null
  temaIds: number[]
  categoriaIds: number[]
  incluirDesarrollo: boolean
  /** Practicar las categorías favoritas de este grupo (el servidor las lee en cada sorteo). */
  grupoId: number | null
}

/** Cuántas preguntas recientes se evitan al pedir la siguiente (los anónimos no guardan nada en el servidor). */
const RECIENTES = 30

function filtrosDeUrl(p: URLSearchParams): Filtros {
  const id = (nombre: string) => {
    const n = Number(p.get(nombre))
    return Number.isInteger(n) && n > 0 ? n : null
  }
  const categoria = id('categoriaId')
  // Puede venir más de un tema (?temaId=1&temaId=2: los que cubren un tema del programa oficial)
  const temas = p.getAll('temaId').map(Number).filter((n) => Number.isInteger(n) && n > 0)
  return {
    oposicionId: id('oposicionId'),
    temaIds: [...new Set(temas)],
    categoriaIds: categoria ? [categoria] : [],
    incluirDesarrollo: false,
    grupoId: id('grupo'),
  }
}

/**
 * Práctica con preguntas aleatorias (plan §7.1). Los enlaces de las estadísticas, la ficha y el plan
 * la abren ya filtrada (?oposicionId=&temaId=&categoriaId=); sin filtros en la dirección, empieza
 * por la primera de «mis oposiciones».
 */
export function Practicar() {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const [parametros] = useSearchParams()
  const mias = useMisOposiciones()
  if (usuario && mias.isPending) {
    return <div aria-busy="true" aria-label={t('comun.cargando')} className="mx-auto h-80 max-w-2xl animate-pulse rounded-tarjeta bg-superficie-2" />
  }
  const deUrl = filtrosDeUrl(parametros)
  const sinFiltros = deUrl.oposicionId === null && deUrl.temaIds.length === 0 && deUrl.categoriaIds.length === 0 && deUrl.grupoId === null
  const inicial = sinFiltros && mias.data?.length ? { ...deUrl, oposicionId: mias.data[0]!.id! } : deUrl
  return <PracticarCon inicial={inicial} mias={mias.data ?? []} />
}

function PracticarCon({ inicial, mias }: { inicial: Filtros; mias: { id?: number; titulo?: string }[] }) {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const [filtros, setFiltros] = useState<Filtros>(inicial)
  const [verFiltros, setVerFiltros] = useState(false)
  const [pregunta, setPregunta] = useState<PreguntaPractica | null>(null)
  // Cambia en cada pregunta servida: la tarjeta se reinicia aunque se repita la misma pregunta.
  const [ronda, setRonda] = useState(0)
  const recientes = useRef<number[]>([])
  const mostradaEn = useRef(0)

  const pedir = useMutation({
    mutationFn: async (f: Filtros) =>
      exigir(
        await api.POST('/api/v1/preguntas/aleatoria', {
          body: {
            oposicionId: f.oposicionId ?? undefined,
            temaIds: f.temaIds,
            categoriaIds: f.categoriaIds,
            incluirDesarrollo: f.incluirDesarrollo,
            excluirIds: recientes.current,
            grupoId: f.grupoId ?? undefined,
          },
        }),
      ),
    onSuccess: (p) => {
      recientes.current = [p.id!, ...recientes.current.filter((x) => x !== p.id)].slice(0, RECIENTES)
      mostradaEn.current = performance.now()
      setPregunta(p)
      setRonda((r) => r + 1)
    },
  })
  const { mutate } = pedir

  const siguiente = useCallback(() => mutate(filtros), [mutate, filtros])

  // Primera pregunta al entrar y cada vez que cambian los filtros.
  useEffect(() => {
    mutate(filtros)
  }, [mutate, filtros])

  async function corregir(opcionId: number | null, dudosa: boolean): Promise<Correccion> {
    const tiempoMs = Math.round(performance.now() - mostradaEn.current)
    const c = exigir(
      await api.POST('/api/v1/preguntas/{id}/corregir', {
        params: { path: { id: pregunta!.id! } },
        body: { versionId: pregunta!.versionId!, opcionId: opcionId ?? undefined, tiempoMs, dudosa },
      }),
    )
    return aCorreccion(c, t)
  }

  const sinPreguntas = pedir.error instanceof ErrorApi && pedir.error.problema.codigo === 'sin-preguntas'
  const metadatos = {
    dificultad: pregunta?.dificultad ? t(`dificultad.niveles.${pregunta.dificultad}`) : undefined,
    oposiciones: (pregunta?.oposiciones ?? []).map((o) => o.nombre!),
    temas: (pregunta?.temas ?? []).map((tm) => tm.titulo!),
    categorias: (pregunta?.categorias ?? []).map((c) => c.nombre!),
  }

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      <div className="flex items-center justify-between gap-3">
        <h1 className="text-3xl font-extrabold">{t('nav.practicar')}</h1>
        <Boton variante="secundario" tamano="sm" onClick={() => setVerFiltros((v) => !v)} aria-expanded={verFiltros}>
          <SlidersHorizontal /> {t('practicar.filtros')}
        </Boton>
      </div>

      {verFiltros ? (
        <PanelFiltros
          filtros={filtros}
          aplicar={(f) => {
            setFiltros(f)
            setVerFiltros(false)
          }}
          cerrar={() => setVerFiltros(false)}
        />
      ) : (
        <ResumenFiltros filtros={filtros} abrir={() => setVerFiltros(true)} />
      )}

      {!verFiltros && mias.length > 1 && (
        <div role="group" aria-label={t('misOposiciones.titulo')} className="flex flex-wrap gap-2">
          {mias.map((o) => (
            <Boton
              key={o.id}
              tamano="sm"
              variante={filtros.oposicionId === o.id && filtros.temaIds.length === 0 ? 'principal' : 'secundario'}
              aria-pressed={filtros.oposicionId === o.id && filtros.temaIds.length === 0}
              onClick={() => setFiltros({ ...SIN_FILTROS, oposicionId: o.id! })}
            >
              {o.titulo}
            </Boton>
          ))}
        </div>
      )}

      {!usuario && (
        <p className="text-sm text-texto-suave">
          {t('practicar.anonimo')}{' '}
          <Link to="/entrar" className="font-semibold text-marca underline">
            {t('nav.entrar')}
          </Link>
        </p>
      )}

      {sinPreguntas ? (
        <Tarjeta className="space-y-3 text-center">
          <p className="font-semibold">{t('practicar.sinPreguntas')}</p>
          <Boton variante="secundario" onClick={() => setVerFiltros(true)}>
            {t('practicar.cambiarFiltros')}
          </Boton>
        </Tarjeta>
      ) : pedir.isError ? (
        <Tarjeta className="space-y-3 text-center">
          <p className="text-fallo">{pedir.error.message}</p>
          <Boton onClick={siguiente}>
            <Shuffle /> {t('practicar.reintentar')}
          </Boton>
        </Tarjeta>
      ) : pregunta ? (
        <>
          <TarjetaPregunta
            key={ronda}
            enunciado={pregunta.enunciado!}
            opciones={(pregunta.opciones ?? []).map((o) => ({ id: o.id!, texto: o.texto! }))}
            tipo={pregunta.tipo === 'DESARROLLO' ? 'DESARROLLO' : 'TEST'}
            metadatos={metadatos}
            aviso={pregunta.revisionVigencia ? t('practicar.avisoVigencia') : undefined}
            corregir={corregir}
            alSiguiente={siguiente}
            permiteDudar={!!usuario}
          />
          {usuario && <AccionesPersonales key={`personal-${ronda}`} preguntaId={pregunta.id!} />}
          {usuario && <FormularioReporte key={`reporte-${ronda}`} preguntaId={pregunta.id!} versionId={pregunta.versionId!} />}
          <p className="text-xs text-texto-suave">
            <Link to={`/retirada?pregunta=${pregunta.id}`} className="underline hover:text-texto">
              {t('retirada.enlacePregunta')}
            </Link>
          </p>
        </>
      ) : (
        <div aria-busy="true" aria-label={t('comun.cargando')} className="h-80 animate-pulse rounded-tarjeta bg-superficie-2" />
      )}
    </div>
  )
}

const SIN_FILTROS: Filtros = { oposicionId: null, temaIds: [], categoriaIds: [], incluirDesarrollo: false, grupoId: null }

/** Bloque del temario a partir de la descripción («I. Organización pública. Tema 3. …»). */
function elementoTema(tm: { id?: number; titulo?: string; orden?: number; descripcion?: string }) {
  const m = /^(.+?)\. Tema (\d+)\./.exec(tm.descripcion ?? '')
  return m
    ? { id: tm.id!, nombre: `${m[2]}. ${tm.titulo}`, grupo: m[1] }
    : { id: tm.id!, nombre: `${tm.orden}. ${tm.titulo}` }
}

function useDatosFiltros(oposicionId: number | null) {
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const temas = useQuery({
    queryKey: ['temas', oposicionId],
    enabled: oposicionId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones/{id}/temas', { params: { path: { id: oposicionId! } } })),
  })
  const categorias = useQuery({ queryKey: ['categorias'], queryFn: async () => exigir(await api.GET('/api/v1/categorias')) })
  return { oposiciones, temas, categorias }
}

/**
 * Filtros de la práctica. Se editan sobre un borrador y solo se aplican al pulsar
 * «Aplicar»: así marcar varios temas no pide una pregunta nueva en cada clic.
 */
function PanelFiltros({ filtros, aplicar, cerrar }: { filtros: Filtros; aplicar: (f: Filtros) => void; cerrar: () => void }) {
  const { t } = useTranslation()
  const [borrador, setBorrador] = useState(filtros)
  const { oposiciones, temas, categorias } = useDatosFiltros(borrador.oposicionId)

  return (
    <Tarjeta className="space-y-3 p-4 sm:p-4">
      {borrador.grupoId !== null && (
        <p className="flex flex-wrap items-center gap-2 rounded-xl bg-marca-suave px-3 py-2 text-sm">
          {t('practicar.usandoFavoritas')}
          <button type="button" className="font-semibold text-marca underline" onClick={() => setBorrador({ ...borrador, grupoId: null })}>
            {t('practicar.quitarFavoritas')}
          </button>
        </p>
      )}
      <div className="flex flex-wrap items-end gap-3">
        <label className="min-w-0 flex-1 basis-56 text-sm font-semibold">
          {t('practicar.oposicion')}
          <select
            value={borrador.oposicionId ?? ''}
            onChange={(e) => setBorrador({ ...borrador, oposicionId: e.target.value ? Number(e.target.value) : null, temaIds: [] })}
            className="mt-1 block h-10 w-full rounded-xl border border-borde bg-superficie px-3 font-normal"
          >
            <option value="">{t('practicar.todas')}</option>
            {oposiciones.data?.contenido?.map((o) => (
              <option key={o.id} value={o.id}>
                {o.titulo}
              </option>
            ))}
          </select>
        </label>
        <label className="flex h-10 items-center gap-2 text-sm">
          <input
            type="checkbox"
            checked={borrador.incluirDesarrollo}
            onChange={(e) => setBorrador({ ...borrador, incluirDesarrollo: e.target.checked })}
            className="size-4 accent-[var(--marca)]"
          />
          {t('practicar.incluirDesarrollo')}
        </label>
      </div>

      {borrador.oposicionId !== null && (temas.data?.length ?? 0) > 0 && (
        <ListaSeleccion
          titulo={t('practicar.temas')}
          elementos={(temas.data ?? []).map(elementoTema)}
          elegidos={borrador.temaIds}
          cambiar={(temaIds) => setBorrador({ ...borrador, temaIds })}
        />
      )}
      {(categorias.data?.length ?? 0) > 0 && (
        <ListaSeleccion
          titulo={t('practicar.categorias')}
          elementos={(categorias.data ?? []).map((c) => ({ id: c.id!, nombre: c.nombre! }))}
          elegidos={borrador.categoriaIds}
          cambiar={(categoriaIds) => setBorrador({ ...borrador, categoriaIds })}
        />
      )}

      <div className="flex flex-wrap gap-2 pt-1">
        <Boton tamano="sm" onClick={() => aplicar(borrador)}>
          {t('practicar.aplicar')}
        </Boton>
        <Boton tamano="sm" variante="secundario" onClick={() => setBorrador(SIN_FILTROS)}>
          {t('practicar.limpiar')}
        </Boton>
        <Boton tamano="sm" variante="fantasma" onClick={cerrar}>
          {t('formulario.cancelar')}
        </Boton>
      </div>
    </Tarjeta>
  )
}

/** Con el panel cerrado: una línea con los filtros activos (pulsar abre el panel). */
function ResumenFiltros({ filtros, abrir }: { filtros: Filtros; abrir: () => void }) {
  const { t } = useTranslation()
  const { oposiciones } = useDatosFiltros(null)
  const partes = [
    filtros.oposicionId !== null && oposiciones.data?.contenido?.find((o) => o.id === filtros.oposicionId)?.titulo,
    filtros.temaIds.length > 0 && t('metadatos.temas', { count: filtros.temaIds.length }),
    filtros.categoriaIds.length > 0 && t('metadatos.categorias', { count: filtros.categoriaIds.length }),
    filtros.incluirDesarrollo && t('practicar.conDesarrollo'),
    filtros.grupoId !== null && t('practicar.favoritasGrupo'),
  ].filter(Boolean) as string[]
  if (partes.length === 0) return null
  return (
    <button type="button" onClick={abrir} className="flex w-full flex-wrap gap-2 text-left" aria-label={t('practicar.cambiarFiltros')}>
      {partes.map((p) => (
        <span key={p} className="max-w-full truncate rounded-full bg-marca-suave px-3 py-1 text-xs font-semibold">
          {p}
        </span>
      ))}
    </button>
  )
}
