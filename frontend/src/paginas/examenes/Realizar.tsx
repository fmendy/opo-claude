import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, CloudOff, Grid3x3, LoaderCircle, Timer } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { AccionesResultado } from '@/componentes/examen/AccionesResultado'
import { AnalisisDudas } from '@/componentes/examen/AnalisisDudas'
import { HojaExamen, IndicePreguntas } from '@/componentes/examen/HojaExamen'
import { ResultadoExamen } from '@/componentes/examen/ResultadoExamen'
import { Boton } from '@/componentes/ui/boton'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import {
  cambios,
  contarRespondidas,
  formatearTiempo,
  nuevaClave,
  respuestasDe,
  type Intento,
  type PreguntaIntento,
  type Respuestas,
} from '@/lib/examenes'
import { cn } from '@/lib/utils'

const ESPERA_GUARDADO_MS = 1500

type EstadoGuardado = 'guardado' | 'pendiente' | 'guardando' | 'error'

/**
 * Hacer un examen con sesión (plan §7.2): todas las preguntas a la vez, guardado automático,
 * cronómetro en simulacro (al acabar el tiempo se corrige solo), comprobar en modo estudio y,
 * al corregir, la nota y la revisión pregunta a pregunta. Se puede salir y reanudar.
 */
export function Realizar() {
  const { t } = useTranslation()
  const { id } = useParams()
  const intentoId = Number(id)
  const consulta = useQuery({
    queryKey: ['intento', intentoId],
    queryFn: async () => exigir(await api.GET('/api/v1/intentos/{id}', { params: { path: { id: intentoId } } })),
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  })

  if (consulta.isPending) return <p aria-busy="true">{t('comun.cargando')}</p>
  if (consulta.isError) return <ErrorOperacion error={consulta.error} />
  const intento = consulta.data
  if (intento.estado === 'FINALIZADO') return <Revision intento={intento} />
  if (intento.estado === 'ABANDONADO') {
    return (
      <Tarjeta className="mx-auto max-w-xl space-y-3">
        <h1 className="text-2xl font-bold">{intento.titulo}</h1>
        <p>{t('examenes.abandonado')}</p>
        <Link to="/examenes" className="font-semibold text-marca underline">
          {t('examenes.volverCatalogo')}
        </Link>
      </Tarjeta>
    )
  }
  return <EnCurso key={intento.id} intento={intento} />
}

function EnCurso({ intento }: { intento: Intento }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const navegar = useNavigate()
  const id = intento.id!
  const [preguntas, setPreguntas] = useState<PreguntaIntento[]>(intento.preguntas ?? [])
  const [respuestas, setRespuestas] = useState<Respuestas>(() => respuestasDe(intento.preguntas ?? []))
  const [dudosas, setDudosas] = useState<ReadonlySet<number>>(() => new Set(intento.dudosas ?? []))
  // Respuestas actuales para el guardado: una marca «Dudo» se envía con la respuesta que ya tiene
  const respuestasActuales = useRef(respuestas)
  const [elegidos, setElegidos] = useState<number[]>(intento.supuestosElegidos ?? [])
  const [guardado, setGuardado] = useState<EstadoGuardado>('guardado')
  const [verIndice, setVerIndice] = useState(false)
  const [confirmar, setConfirmar] = useState(false)
  const [comprobando, setComprobando] = useState<number | null>(null)
  const pendientes = useRef(new Map<number, number | null>())
  const dudasPendientes = useRef(new Map<number, boolean>())
  const elegidosPendientes = useRef<number[] | null>(null)
  const temporizador = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  const clave = useRef<string | null>(null)
  const estudio = intento.modo === 'ESTUDIO'

  /** Envía lo que haya pendiente. Devuelve false si falla (se reintentará con el siguiente cambio). */
  const guardar = useCallback(async () => {
    clearTimeout(temporizador.current)
    if (pendientes.current.size === 0 && dudasPendientes.current.size === 0 && elegidosPendientes.current === null) {
      setGuardado('guardado')
      return true
    }
    const enviados = new Map(pendientes.current)
    const dudas = new Map(dudasPendientes.current)
    const supuestos = elegidosPendientes.current
    setGuardado('guardando')
    const r = await api.PUT('/api/v1/intentos/{id}/respuestas', {
      params: { path: { id } },
      body: {
        respuestas: cambios(enviados, dudas, respuestasActuales.current),
        supuestosElegidos: supuestos ?? undefined,
      },
    })
    if (r.error) {
      setGuardado('error')
      return false
    }
    for (const [orden, valor] of enviados) {
      if (pendientes.current.get(orden) === valor) pendientes.current.delete(orden)
    }
    for (const [orden, valor] of dudas) {
      if (dudasPendientes.current.get(orden) === valor) dudasPendientes.current.delete(orden)
    }
    if (elegidosPendientes.current === supuestos) elegidosPendientes.current = null
    const todo = pendientes.current.size === 0 && dudasPendientes.current.size === 0 && elegidosPendientes.current === null
    setGuardado(todo ? 'guardado' : 'pendiente')
    return true
  }, [id])

  const programar = useCallback(() => {
    setGuardado('pendiente')
    clearTimeout(temporizador.current)
    temporizador.current = setTimeout(() => void guardar(), ESPERA_GUARDADO_MS)
  }, [guardar])

  const responder = useCallback(
    (orden: number, opcionId: number | null) => {
      setRespuestas((r) => ({ ...r, [orden]: opcionId }))
      respuestasActuales.current = { ...respuestasActuales.current, [orden]: opcionId }
      pendientes.current.set(orden, opcionId)
      programar()
    },
    [programar],
  )

  const dudar = useCallback(
    (orden: number, dudosa: boolean) => {
      setDudosas((d) => {
        const nuevas = new Set(d)
        if (dudosa) nuevas.add(orden)
        else nuevas.delete(orden)
        return nuevas
      })
      dudasPendientes.current.set(orden, dudosa)
      programar()
    },
    [programar],
  )

  const elegir = useCallback(
    (ids: number[]) => {
      setElegidos(ids)
      elegidosPendientes.current = ids
      programar()
    },
    [programar],
  )

  // Al ocultar la pestaña o salir, se guarda lo pendiente
  useEffect(() => {
    const alOcultar = () => {
      if (document.visibilityState === 'hidden') void guardar()
    }
    document.addEventListener('visibilitychange', alOcultar)
    return () => {
      document.removeEventListener('visibilitychange', alOcultar)
      void guardar()
    }
  }, [guardar])

  // Avisa al cerrar la pestaña si queda algo sin guardar
  useEffect(() => {
    const antesDeSalir = (e: BeforeUnloadEvent) => {
      if (pendientes.current.size > 0 || dudasPendientes.current.size > 0) e.preventDefault()
    }
    window.addEventListener('beforeunload', antesDeSalir)
    return () => window.removeEventListener('beforeunload', antesDeSalir)
  }, [])

  const corregir = useMutation({
    mutationFn: async () => {
      clearTimeout(temporizador.current)
      clave.current ??= nuevaClave()
      return exigir(
        await api.POST('/api/v1/intentos/{id}/corregir', {
          params: { path: { id }, header: { 'Idempotency-Key': clave.current } },
          body: {
            respuestas: cambios(pendientes.current, dudasPendientes.current, respuestasActuales.current),
            supuestosElegidos: elegidosPendientes.current ?? undefined,
          },
        }),
      )
    },
    onSuccess: (corregido) => {
      pendientes.current.clear()
      dudasPendientes.current.clear()
      cliente.setQueryData(['intento', id], corregido)
      void cliente.invalidateQueries({ queryKey: ['intentos'] })
      void cliente.invalidateQueries({ queryKey: ['estadisticas'] })
      window.scrollTo({ top: 0 })
    },
  })

  const abandonar = useMutation({
    mutationFn: async () => {
      const r = await api.POST('/api/v1/intentos/{id}/abandonar', { params: { path: { id } } })
      if (r.error) exigir(r)
    },
    onSuccess: () => {
      pendientes.current.clear()
      dudasPendientes.current.clear()
      void cliente.invalidateQueries({ queryKey: ['intentos'] })
      navegar('/examenes?vista=intentos')
    },
  })

  const comprobar = useCallback(
    async (orden: number) => {
      setComprobando(orden)
      try {
        const opcionId = respuestas[orden] ?? undefined
        pendientes.current.delete(orden)
        dudasPendientes.current.delete(orden)
        const p = exigir(
          await api.POST('/api/v1/intentos/{id}/preguntas/{orden}/comprobar', {
            params: { path: { id, orden } },
            body: { opcionId, dudosa: dudosas.has(orden) },
          }),
        )
        setPreguntas((lista) => lista.map((x) => (x.orden === orden ? p : x)))
      } finally {
        setComprobando(null)
      }
    },
    [id, respuestas, dudosas],
  )

  const total = preguntas.length
  const respondidas = contarRespondidas(respuestas)

  return (
    <div className="space-y-5">
      <div className="sticky top-16 z-20 -mx-4 border-b border-borde bg-fondo/95 px-4 py-2 backdrop-blur">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
          <div className="min-w-0 flex-1">
            <h1 className="truncate text-lg font-bold">{intento.titulo}</h1>
            <p className="flex flex-wrap items-center gap-x-3 text-xs text-texto-suave">
              <Etiqueta>{estudio ? t('examenes.modoEstudio') : t('examenes.modoSimulacro')}</Etiqueta>
              <span>{t('examenes.respondidas', { n: respondidas, total })}</span>
              <IndicadorGuardado estado={guardado} reintentar={() => void guardar()} />
            </p>
          </div>
          {intento.segundosRestantes !== undefined && intento.segundosRestantes !== null && (
            <Cronometro segundos={intento.segundosRestantes} alAcabar={() => corregir.mutate()} />
          )}
          <Boton variante="secundario" tamano="sm" onClick={() => setVerIndice((v) => !v)} aria-expanded={verIndice}>
            <Grid3x3 /> <span className="hidden sm:inline">{t('examenes.indice')}</span>
          </Boton>
          {confirmar ? (
            <Boton tamano="sm" variante="acento" onClick={() => corregir.mutate()} disabled={corregir.isPending}>
              {t('examenes.confirmarCorreccion', { count: total - respondidas })}
            </Boton>
          ) : (
            <Boton tamano="sm" onClick={() => setConfirmar(true)}>
              <CheckCircle2 /> {t('examenes.corregir')}
            </Boton>
          )}
        </div>
        {verIndice && (
          <div className="mt-2 max-h-[40vh] overflow-y-auto pb-1">
            <IndicePreguntas preguntas={preguntas} respuestas={respuestas} dudosas={dudosas} />
          </div>
        )}
        {corregir.error && <div className="mt-2"><ErrorOperacion error={corregir.error} /></div>}
      </div>

      {(intento.supuestosAResolver ?? 0) > 0 && (
        <Tarjeta className="text-sm">{t('examenes.instruccionSupuestos', { count: intento.supuestosAResolver ?? 1 })}</Tarjeta>
      )}

      <HojaExamen
        secciones={intento.secciones ?? []}
        supuestosAResolver={intento.supuestosAResolver}
        preguntas={preguntas}
        respuestas={respuestas}
        elegidos={elegidos}
        alResponder={responder}
        alElegir={elegir}
        alComprobar={estudio ? (o) => void comprobar(o) : undefined}
        comprobando={comprobando}
        dudosas={dudosas}
        alDudar={dudar}
      />

      <div className="flex flex-wrap justify-between gap-3">
        <Boton variante="fantasma" onClick={() => abandonar.mutate()} disabled={abandonar.isPending}>
          {t('examenes.abandonar')}
        </Boton>
        <Boton onClick={() => (confirmar ? corregir.mutate() : setConfirmar(true))} disabled={corregir.isPending}>
          {confirmar ? t('examenes.confirmarCorreccion', { count: total - respondidas }) : t('examenes.corregir')}
        </Boton>
      </div>
    </div>
  )
}

function IndicadorGuardado({ estado, reintentar }: { estado: EstadoGuardado; reintentar: () => void }) {
  const { t } = useTranslation()
  return (
    <span role="status" className="inline-flex items-center gap-1">
      {estado === 'guardando' && <LoaderCircle aria-hidden className="size-3.5 animate-spin" />}
      {estado === 'error' ? (
        <button type="button" onClick={reintentar} className="inline-flex items-center gap-1 font-semibold text-fallo underline">
          <CloudOff aria-hidden className="size-3.5" /> {t('examenes.errorGuardado')}
        </button>
      ) : (
        t(`examenes.guardado_${estado}`)
      )}
    </span>
  )
}

/** Cuenta atrás. Se recalcula con el reloj, no sumando segundos (no se desvía si la pestaña duerme). */
function Cronometro({ segundos, alAcabar }: { segundos: number; alAcabar: () => void }) {
  const { t } = useTranslation()
  const [fin] = useState(() => Date.now() + segundos * 1000)
  const [quedan, setQuedan] = useState(segundos)
  const acabado = useRef(false)
  const alAcabarRef = useRef(alAcabar)
  useEffect(() => {
    alAcabarRef.current = alAcabar
  }, [alAcabar])
  useEffect(() => {
    const intervalo = setInterval(() => {
      const s = Math.max(0, Math.round((fin - Date.now()) / 1000))
      setQuedan(s)
      if (s === 0 && !acabado.current) {
        acabado.current = true
        alAcabarRef.current()
      }
    }, 1000)
    return () => clearInterval(intervalo)
  }, [fin])
  const poco = quedan <= 300
  return (
    <p
      className={cn('inline-flex items-center gap-1.5 rounded-full px-3 py-1 font-mono text-sm font-bold', poco ? 'bg-fallo-suave text-fallo' : 'bg-superficie-2')}
      aria-label={t('examenes.tiempoRestante', { tiempo: formatearTiempo(quedan) })}
    >
      <Timer aria-hidden className="size-4" />
      <span aria-hidden>{formatearTiempo(quedan)}</span>
      {/* Aviso para lectores de pantalla solo en momentos clave, no cada segundo */}
      <span className="sr-only" aria-live="polite">
        {quedan === 300 || quedan === 60 ? t('examenes.tiempoRestante', { tiempo: formatearTiempo(quedan) }) : ''}
      </span>
    </p>
  )
}

function Revision({ intento }: { intento: Intento }) {
  const { t } = useTranslation()
  const [soloFalladas, setSoloFalladas] = useState(false)
  const preguntas = intento.preguntas ?? []
  const dudosas = new Set(intento.dudosas ?? [])
  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-3xl font-extrabold">{intento.titulo}</h1>
        <p className="text-sm text-texto-suave">
          {intento.modo === 'ESTUDIO' ? t('examenes.modoEstudio') : t('examenes.modoSimulacro')}
          {intento.fechaFin && ` · ${new Date(intento.fechaFin).toLocaleString('es-ES')}`}
        </p>
      </div>
      {intento.resultado && (
        <ResultadoExamen resultado={intento.resultado}>
          {intento.analisisDudas && <AnalisisDudas analisis={intento.analisisDudas} nota={intento.resultado.nota ?? 0} />}
          <AccionesResultado intento={intento} />
        </ResultadoExamen>
      )}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-xl font-bold">{t('examenes.revision')}</h2>
        <label className="flex items-center gap-2 text-sm font-semibold">
          <input type="checkbox" className="size-5" checked={soloFalladas} onChange={(e) => setSoloFalladas(e.target.checked)} />
          {t('examenes.soloFalladas')}
        </label>
      </div>
      <details className="rounded-tarjeta border border-borde bg-superficie p-3">
        <summary className="cursor-pointer text-sm font-semibold">{t('examenes.indice')}</summary>
        <div className="mt-2">
          <IndicePreguntas preguntas={preguntas} respuestas={respuestasDe(preguntas)} dudosas={dudosas} />
        </div>
      </details>
      <HojaExamen
        secciones={intento.secciones ?? []}
        supuestosAResolver={intento.supuestosAResolver}
        preguntas={preguntas}
        respuestas={respuestasDe(preguntas)}
        elegidos={intento.supuestosElegidos ?? []}
        soloFalladas={soloFalladas}
        dudosas={dudosas}
        clasificarFallos
      />
    </div>
  )
}
