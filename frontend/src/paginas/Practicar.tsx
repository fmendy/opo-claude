import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Eye, ListChecks, RotateCcw, Shuffle, SlidersHorizontal } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { api, exigir, ErrorApi } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { useSesion } from '@/auth/sesion'
import { AccionesPersonales } from '@/componentes/AccionesPersonales'
import { ElegirMotivo } from '@/componentes/ElegirMotivo'
import { FormularioReporte } from '@/componentes/FormularioReporte'
import { TarjetaPregunta, type Correccion } from '@/componentes/TarjetaPregunta'
import { Boton } from '@/componentes/ui/boton'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { ListaSeleccion } from '@/componentes/ListaSeleccion'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { anotar, bloqueTerminado, duracion, nuevoBloque, TAMANOS_BLOQUE, type Bloque } from '@/lib/bloque'
import { useMisOposiciones } from '@/lib/misOposiciones'
import { cn } from '@/lib/utils'
import { aCorreccion } from '@/lib/repaso'
import { aPeticion, dePeticion, guardarUltimos, leerUltimos, SIN_FILTROS, sinFiltros, type Filtros } from '@/lib/filtrosPractica'

type PreguntaPractica = components['schemas']['PreguntaPractica']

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
    soloNuevas: false,
    normaId: id('normaId'),
    articuloDesde: id('desde'),
    articuloHasta: id('hasta'),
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
  // Sin filtros en la dirección: los últimos usados en este navegador o la primera de mis oposiciones
  const ultimos = usuario ? leerUltimos() : null
  const inicial = !sinFiltros(deUrl) ? deUrl : ultimos ?? (mias.data?.length ? { ...deUrl, oposicionId: mias.data[0]!.id! } : deUrl)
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
  // Ronda en la que se falló la pregunta: entonces se pregunta por qué (cuaderno de errores)
  const [falloEn, setFalloEn] = useState<number | null>(null)
  const recientes = useRef<number[]>([])
  const mostradaEn = useRef(0)
  const cliente = useQueryClient()
  // Bloque de práctica: null = práctica libre (?bloque=N lo empieza, p. ej. desde «Hoy» o los primeros pasos)
  const [bloqueUrl] = useState(() => Number(new URLSearchParams(window.location.search).get('bloque')))
  const [bloque, setBloque] = useState<Bloque | null>(() =>
    Number.isInteger(bloqueUrl) && bloqueUrl > 0 && bloqueUrl <= 100 ? nuevoBloque(bloqueUrl) : null,
  )
  const terminado = bloqueTerminado(bloque)

  const pedir = useMutation({
    mutationFn: async (f: Filtros) =>
      exigir(
        await api.POST('/api/v1/preguntas/aleatoria', {
          body: { ...aPeticion(f), excluirIds: recientes.current },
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

  // Con el bloque completo no se pide otra: se muestra su resumen
  const siguiente = useCallback(() => {
    if (!terminado) mutate(filtros)
  }, [mutate, filtros, terminado])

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
    if (bloque && c.correcta !== undefined && c.correcta !== null) {
      const texto = (id?: number | null) => pregunta!.opciones?.find((o) => o.id === id)?.texto ?? ''
      setBloque((b) =>
        b &&
        anotar(b, {
          acierto: c.correcta === true,
          enBlanco: opcionId === null,
          dudosa,
          tiempoMs,
          fallo: { preguntaId: pregunta!.id!, enunciado: pregunta!.enunciado!, correcta: texto(c.opcionCorrectaId), elegida: opcionId === null ? null : texto(opcionId) },
        }),
      )
    }
    if (usuario && c.correcta === false) setFalloEn(ronda)
    void cliente.invalidateQueries({ queryKey: ['cobertura'] })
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
            if (usuario) guardarUltimos(f)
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
              onClick={() => {
                const f = { ...SIN_FILTROS, oposicionId: o.id! }
                setFiltros(f)
                guardarUltimos(f)
              }}
            >
              {o.titulo}
            </Boton>
          ))}
        </div>
      )}

      {usuario && !verFiltros && (
        <FiltrosGuardados
          aplicar={(f) => {
            setFiltros(f)
            guardarUltimos(f)
          }}
        />
      )}
      {usuario && !verFiltros && <LineaCobertura filtros={filtros} />}
      {usuario && !verFiltros && (
        <SelectorBloque
          bloque={bloque}
          elegir={(n) => {
            // Volver a elegir el mismo tamaño no reinicia el bloque (el foco se queda en el botón
            // y cada Intro para responder lo pulsaría otra vez)
            if (n === (bloque?.tamano ?? 0) && !terminado) return
            setBloque(n === 0 ? null : nuevoBloque(n))
            if (terminado) mutate(filtros)
          }}
        />
      )}

      {!usuario && (
        <p className="text-sm text-texto-suave">
          {t('practicar.anonimo')}{' '}
          <Link to="/entrar" className="font-semibold text-marca underline">
            {t('nav.entrar')}
          </Link>
        </p>
      )}

      {terminado && bloque ? (
        <ResumenBloque
          bloque={bloque}
          otro={() => {
            setBloque(nuevoBloque(bloque.tamano))
            mutate(filtros)
          }}
          libre={() => {
            setBloque(null)
            mutate(filtros)
          }}
        />
      ) : sinPreguntas ? (
        <Tarjeta className="space-y-3 text-center">
          <p className="font-semibold">{filtros.soloNuevas ? t('practicar.todasVistas') : t('practicar.sinPreguntas')}</p>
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
          {usuario && falloEn === ronda && <ElegirMotivo key={`motivo-${ronda}`} preguntaId={pregunta.id!} />}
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


/** «Has visto X de Y» con los filtros actuales (solo con sesión). */
function LineaCobertura({ filtros }: { filtros: Filtros }) {
  const { t } = useTranslation()
  const cobertura = useQuery({
    queryKey: [
      'cobertura',
      filtros.oposicionId,
      filtros.temaIds,
      filtros.categoriaIds,
      filtros.incluirDesarrollo,
      filtros.grupoId,
      filtros.normaId,
      filtros.articuloDesde,
      filtros.articuloHasta,
    ],
    queryFn: async () =>
      exigir(
        await api.POST('/api/v1/preguntas/cobertura', {
          body: { ...aPeticion(filtros), soloNuevas: undefined },
        }),
      ),
  })
  const c = cobertura.data
  if (!c || !c.total) return null
  const porcentaje = Math.round(((c.vistas ?? 0) / c.total) * 100)
  return (
    <p className="flex items-center gap-2 text-sm text-texto-suave">
      <Eye aria-hidden className="size-4 shrink-0" />
      {t('practicar.cobertura', { vistas: c.vistas ?? 0, count: c.total, porcentaje })}
    </p>
  )
}

/** Practicar en bloques de N preguntas con un resumen al final, o en libre. */
function SelectorBloque({ bloque, elegir }: { bloque: Bloque | null; elegir: (n: number) => void }) {
  const { t } = useTranslation()
  const actual = bloque?.tamano ?? 0
  return (
    <div className="flex flex-wrap items-center gap-2 text-sm">
      <span className="font-semibold text-texto-suave">{t('practicar.bloque.titulo')}</span>
      <div role="group" aria-label={t('practicar.bloque.titulo')} className="flex rounded-xl border border-borde bg-superficie p-1">
        {TAMANOS_BLOQUE.map((n) => (
          <button
            key={n}
            type="button"
            aria-pressed={actual === n}
            onClick={(e) => {
              // Sin foco en el selector: el Intro de responder con el teclado no debe volver a pulsarlo
              e.currentTarget.blur()
              elegir(n)
            }}
            className={cn('rounded-lg px-2.5 py-1 font-semibold', actual === n ? 'bg-marca text-marca-contraste' : 'text-texto-suave hover:bg-superficie-2')}
          >
            {n === 0 ? t('practicar.bloque.libre') : n}
          </button>
        ))}
      </div>
      {bloque && (
        <span role="status" className="text-texto-suave">
          {t('practicar.bloque.progreso', { hechas: bloque.hechas, total: bloque.tamano, aciertos: bloque.aciertos })}
        </span>
      )}
    </div>
  )
}

/** Resumen al terminar un bloque: cifras, tiempo y las falladas para revisarlas. */
function ResumenBloque({ bloque, otro, libre }: { bloque: Bloque; otro: () => void; libre: () => void }) {
  const { t } = useTranslation()
  const porcentaje = bloque.hechas > 0 ? Math.round((bloque.aciertos / bloque.hechas) * 100) : 0
  return (
    <Tarjeta className="space-y-4">
      <h2 className="flex items-center gap-2 text-xl font-bold">
        <ListChecks aria-hidden className="size-6 text-marca" /> {t('practicar.bloque.terminado', { count: bloque.tamano })}
      </h2>
      <p className="font-titulo text-4xl font-extrabold">{porcentaje} %</p>
      <dl className="grid grid-cols-2 gap-2 text-sm sm:grid-cols-5">
        {(
          [
            ['aciertos', bloque.aciertos],
            ['fallos', bloque.fallos],
            ['blancos', bloque.blancos],
            ['dudosas', bloque.dudosas],
          ] as const
        ).map(([k, v]) => (
          <div key={k}>
            <dt className="text-texto-suave">{t(`practicar.bloque.${k}`)}</dt>
            <dd className="text-lg font-bold">{v}</dd>
          </div>
        ))}
        <div>
          <dt className="text-texto-suave">{t('practicar.bloque.tiempo')}</dt>
          <dd className="text-lg font-bold">{duracion(bloque.tiempoMs)}</dd>
        </div>
      </dl>
      {bloque.fallados.length > 0 && (
        <div className="space-y-2">
          <h3 className="font-semibold">{t('practicar.bloque.revisar')}</h3>
          <ol className="space-y-2 text-sm">
            {bloque.fallados.map((f, i) => (
              <li key={`${f.preguntaId}-${i}`} className="rounded-xl bg-superficie-2 p-3">
                <p className="font-semibold">{f.enunciado}</p>
                <p className="text-acierto">{t('practicar.bloque.correcta', { texto: f.correcta })}</p>
                <p className="text-texto-suave">{f.elegida === null ? t('pregunta.enBlanco') : t('practicar.bloque.tuRespuesta', { texto: f.elegida })}</p>
              </li>
            ))}
          </ol>
        </div>
      )}
      <div className="flex flex-wrap gap-2">
        <Boton onClick={otro}>
          <RotateCcw /> {t('practicar.bloque.otro')}
        </Boton>
        {bloque.fallados.length > 0 && (
          <Boton variante="secundario" comoHijo>
            <Link to="/repaso">{t('practicar.bloque.irRepaso')}</Link>
          </Boton>
        )}
        <Boton variante="fantasma" onClick={libre}>
          {t('practicar.bloque.seguirLibre')}
        </Boton>
      </div>
    </Tarjeta>
  )
}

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
  const usuario = useSesion((s) => s.usuario)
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
        {usuario && (
          <label className="flex h-10 items-center gap-2 text-sm">
            <input
              type="checkbox"
              checked={borrador.soloNuevas}
              onChange={(e) => setBorrador({ ...borrador, soloNuevas: e.target.checked })}
              className="size-4 accent-[var(--marca)]"
            />
            {t('practicar.soloNuevas')}
          </label>
        )}
      </div>

      {borrador.oposicionId !== null && (temas.data?.length ?? 0) > 0 && (
        <ListaSeleccion
          titulo={t('practicar.temas')}
          elementos={(temas.data ?? []).map(elementoTema)}
          elegidos={borrador.temaIds}
          cambiar={(temaIds) => setBorrador({ ...borrador, temaIds })}
        />
      )}
      <FiltroNorma borrador={borrador} cambiar={setBorrador} />
      {(categorias.data?.length ?? 0) > 0 && (
        <ListaSeleccion
          titulo={t('practicar.categorias')}
          elementos={(categorias.data ?? []).map((c) => ({ id: c.id!, nombre: c.nombre! }))}
          elegidos={borrador.categoriaIds}
          cambiar={(categoriaIds) => setBorrador({ ...borrador, categoriaIds })}
        />
      )}

      {usuario && <GuardarFiltros filtros={borrador} alGuardar={() => aplicar(borrador)} />}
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

/** Filtros guardados con un nombre: un clic los aplica; la cruz los borra. */
function FiltrosGuardados({ aplicar }: { aplicar: (f: Filtros) => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const guardados = useQuery({ queryKey: ['filtros-practica'], queryFn: async () => exigir(await api.GET('/api/v1/filtros-practica')) })
  const borrar = useMutation({
    mutationFn: async (id: number) => {
      const r = await api.DELETE('/api/v1/filtros-practica/{id}', { params: { path: { id } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => void cliente.invalidateQueries({ queryKey: ['filtros-practica'] }),
  })
  if (!guardados.data?.length) return null
  return (
    <div role="group" aria-label={t('practicar.guardados.titulo')} className="flex flex-wrap items-center gap-2 text-sm">
      <span className="font-semibold text-texto-suave">{t('practicar.guardados.titulo')}</span>
      {guardados.data.map((g) => (
        <span key={g.id} className="inline-flex items-center overflow-hidden rounded-full border border-borde bg-superficie">
          <button type="button" onClick={() => aplicar(dePeticion(g.filtros))} className="px-3 py-1 font-semibold hover:bg-marca-suave">
            {g.nombre}
          </button>
          <button
            type="button"
            onClick={() => borrar.mutate(g.id!)}
            disabled={borrar.isPending}
            aria-label={t('practicar.guardados.borrar', { nombre: g.nombre })}
            className="border-l border-borde px-2 py-1 text-texto-suave hover:text-fallo"
          >
            ×
          </button>
        </span>
      ))}
    </div>
  )
}

/** Guardar el borrador de filtros con un nombre (si ya existe, se sustituye). */
function GuardarFiltros({ filtros, alGuardar }: { filtros: Filtros; alGuardar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [nombre, setNombre] = useState('')
  const guardar = useMutation({
    mutationFn: async () => exigir(await api.PUT('/api/v1/filtros-practica', { body: { nombre: nombre.trim(), filtros: aPeticion(filtros) } })),
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['filtros-practica'] })
      setNombre('')
      alGuardar()
    },
  })
  return (
    <div className="space-y-1 rounded-xl bg-superficie-2 p-3">
      <div className="flex flex-wrap items-end gap-2">
        <label className="min-w-0 flex-1 basis-48 text-sm font-semibold">
          {t('practicar.guardados.nombre')}
          <input
            maxLength={80}
            value={nombre}
            onChange={(e) => setNombre(e.target.value)}
            placeholder={t('practicar.guardados.ejemplo')}
            className="mt-1 block h-9 w-full rounded-lg border border-borde bg-superficie px-2 font-normal"
          />
        </label>
        <Boton tamano="sm" variante="secundario" disabled={!nombre.trim() || guardar.isPending} onClick={() => guardar.mutate()}>
          {t('practicar.guardados.guardar')}
        </Boton>
      </div>
      <ErrorOperacion error={guardar.error} />
    </div>
  )
}

/** Norma citada en el fundamento y, opcionalmente, un rango de artículos (con cuántas preguntas tiene cada uno). */
function FiltroNorma({ borrador, cambiar }: { borrador: Filtros; cambiar: (f: Filtros) => void }) {
  const { t } = useTranslation()
  const normas = useQuery({ queryKey: ['normas-con-preguntas'], queryFn: async () => exigir(await api.GET('/api/v1/preguntas/normas')) })
  const articulos = useQuery({
    queryKey: ['articulos', borrador.normaId],
    enabled: borrador.normaId !== null,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/preguntas/normas/{normaId}/articulos', { params: { path: { normaId: borrador.normaId! } } })),
  })
  const numero = (v: string) => (v && Number(v) >= 0 ? Number(v) : null)
  const [buscarArticulo, setBuscarArticulo] = useState('')
  return (
    <div className="space-y-2">
      <label className="block text-sm font-semibold">
        {t('practicar.norma.titulo')}
        <select
          value={borrador.normaId ?? ''}
          onChange={(e) =>
            cambiar({ ...borrador, normaId: e.target.value ? Number(e.target.value) : null, articuloDesde: null, articuloHasta: null })
          }
          className="mt-1 block h-10 w-full rounded-xl border border-borde bg-superficie px-3 font-normal"
        >
          <option value="">{t('practicar.norma.todas')}</option>
          {normas.data?.map((n) => (
            <option key={n.normaId} value={n.normaId}>
              {n.titulo} ({n.preguntas})
            </option>
          ))}
        </select>
      </label>
      {borrador.normaId !== null && (
        <>
          <div className="flex flex-wrap items-end gap-3 text-sm">
            <label className="font-semibold">
              {t('practicar.norma.desde')}
              <input
                type="number"
                min={0}
                value={borrador.articuloDesde ?? ''}
                onChange={(e) => cambiar({ ...borrador, articuloDesde: numero(e.target.value) })}
                className="mt-1 block h-9 w-24 rounded-lg border border-borde bg-superficie px-2 font-normal"
              />
            </label>
            <label className="font-semibold">
              {t('practicar.norma.hasta')}
              <input
                type="number"
                min={0}
                value={borrador.articuloHasta ?? ''}
                onChange={(e) => cambiar({ ...borrador, articuloHasta: numero(e.target.value) })}
                className="mt-1 block h-9 w-24 rounded-lg border border-borde bg-superficie px-2 font-normal"
              />
            </label>
          </div>
          {(articulos.data?.length ?? 0) > 0 && (
            <details className="space-y-2 rounded-xl border border-borde px-3 py-2">
              <summary className="cursor-pointer text-sm font-semibold">
                {t('practicar.norma.articulosConPreguntas', { count: articulos.data!.length })}
              </summary>
              <p className="text-xs text-texto-suave">{t('practicar.norma.articulosAyuda')}</p>
              <input
                type="search"
                inputMode="numeric"
                value={buscarArticulo}
                onChange={(e) => setBuscarArticulo(e.target.value.replace(/\D/g, ''))}
                placeholder={t('practicar.norma.buscarArticulo')}
                aria-label={t('practicar.norma.buscarArticulo')}
                className="h-9 w-40 rounded-lg border border-borde bg-superficie px-2 text-sm"
              />
              <div className="flex max-h-40 flex-wrap gap-1.5 overflow-y-auto">
                {articulos.data!.filter((a) => !buscarArticulo || String(a.articulo).startsWith(buscarArticulo)).map((a) => {
                  const elegido = borrador.articuloDesde === a.articulo && borrador.articuloHasta === a.articulo
                  return (
                    <button
                      key={a.articulo}
                      type="button"
                      aria-pressed={elegido}
                      onClick={() => cambiar({ ...borrador, articuloDesde: a.articulo!, articuloHasta: a.articulo! })}
                      className={cn(
                        'rounded-full border px-2 py-0.5 text-xs',
                        elegido ? 'border-marca bg-marca-suave font-semibold' : 'border-borde text-texto-suave hover:bg-superficie-2',
                      )}
                    >
                      {t('practicar.norma.articulo', { n: a.articulo, count: a.preguntas })}
                    </button>
                  )
                })}
              </div>
            </details>
          )}
        </>
      )}
    </div>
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
    filtros.soloNuevas && t('practicar.soloNuevasCorto'),
    filtros.normaId !== null &&
      (filtros.articuloDesde !== null || filtros.articuloHasta !== null
        ? t('practicar.norma.resumenArticulos', { desde: filtros.articuloDesde ?? '…', hasta: filtros.articuloHasta ?? '…' })
        : t('practicar.norma.resumen')),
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
