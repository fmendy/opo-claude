import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2, Grid3x3, Info, Timer } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { HojaExamen, IndicePreguntas } from '@/componentes/examen/HojaExamen'
import { ResultadoExamen } from '@/componentes/examen/ResultadoExamen'
import { Boton } from '@/componentes/ui/boton'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import {
  contarRespondidas,
  formatearTiempo,
  type PreguntaIntento,
  type Respuestas,
  type Resultado,
  type Seccion,
} from '@/lib/examenes'

/** Intento sin sesión: vive en el navegador (plan §7.2) y se corrige en el servidor sin guardar nada. */
interface IntentoLocal {
  titulo: string
  secciones: Seccion[]
  supuestosAResolver: number | null
  preguntas: PreguntaIntento[]
  respuestas: Respuestas
  elegidos: number[]
  /** Fin del tiempo (ms) en simulacro. */
  fin: number | null
  resultado?: Resultado
}

const clave = (tipo: string, id: number) => `opo-examen-sin-sesion:${tipo}:${id}`

function leer(k: string): IntentoLocal | null {
  try {
    const v = localStorage.getItem(k)
    return v ? (JSON.parse(v) as IntentoLocal) : null
  } catch {
    return null
  }
}

function escribir(k: string, v: IntentoLocal | null) {
  try {
    if (v) localStorage.setItem(k, JSON.stringify(v))
    else localStorage.removeItem(k)
  } catch {
    // Sin almacenamiento (modo privado): el intento solo dura mientras la página esté abierta
  }
}

export function RealizarSinSesion() {
  const { t } = useTranslation()
  const { tipo = 'oficial', id } = useParams()
  const [parametros] = useSearchParams()
  const numero = Number(id)
  const k = clave(tipo, numero)
  const simulacro = parametros.get('modo') === 'SIMULACRO'
  const [local, setLocal] = useState<IntentoLocal | null>(() => leer(k))

  const descarga = useQuery({
    queryKey: ['sin-sesion', tipo, numero],
    enabled: local === null,
    staleTime: Infinity,
    gcTime: 0,
    queryFn: async (): Promise<IntentoLocal> => {
      if (tipo === 'plantilla') {
        const d = exigir(await api.GET('/api/v1/plantillas/{id}/preguntas', { params: { path: { id: numero } } }))
        const minutos = d.plantilla?.resumen?.duracionMinutos
        return {
          titulo: d.plantilla?.resumen?.titulo ?? '',
          secciones: [],
          supuestosAResolver: null,
          preguntas: d.preguntas ?? [],
          respuestas: {},
          elegidos: [],
          fin: simulacro && minutos ? Date.now() + minutos * 60_000 : null,
        }
      }
      const d = exigir(await api.GET('/api/v1/examenes/oficiales/{id}/preguntas', { params: { path: { id: numero } } }))
      const minutos = d.examen?.resumen?.duracionMinutos
      return {
        titulo: d.examen?.resumen?.titulo ?? '',
        secciones: d.examen?.secciones ?? [],
        supuestosAResolver: d.examen?.supuestosAResolver ?? null,
        preguntas: d.preguntas ?? [],
        respuestas: {},
        elegidos: [],
        fin: simulacro && minutos ? Date.now() + minutos * 60_000 : null,
      }
    },
  })

  // Hasta el primer cambio se usa lo descargado; desde entonces, el estado (que va a localStorage)
  const actual = local ?? descarga.data ?? null
  const actualizar = useCallback(
    (cambio: (l: IntentoLocal) => IntentoLocal) => {
      setLocal((l) => {
        const base = l ?? descarga.data
        if (!base) return l
        const nuevo = cambio(base)
        escribir(k, nuevo)
        return nuevo
      })
    },
    [k, descarga.data],
  )

  if (!actual) {
    if (descarga.isError) return <ErrorOperacion error={descarga.error} />
    return <p aria-busy="true">{t('comun.cargando')}</p>
  }
  return (
    <Hoja
      local={actual}
      tipo={tipo}
      id={numero}
      actualizar={actualizar}
      reiniciar={() => {
        escribir(k, null)
        setLocal(null)
        void descarga.refetch()
      }}
    />
  )
}

function Hoja({
  local,
  tipo,
  id,
  actualizar,
  reiniciar,
}: {
  local: IntentoLocal
  tipo: string
  id: number
  actualizar: (c: (l: IntentoLocal) => IntentoLocal) => void
  reiniciar: () => void
}) {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const [verIndice, setVerIndice] = useState(false)
  const [soloFalladas, setSoloFalladas] = useState(false)
  const corregido = local.resultado !== undefined

  const corregir = useMutation({
    mutationFn: async () => {
      const respuestas = local.preguntas.map((p) => ({
        orden: p.orden!,
        preguntaId: p.preguntaId!,
        versionId: p.versionId!,
        opcionId: local.respuestas[p.orden!] ?? undefined,
      }))
      return tipo === 'plantilla'
        ? exigir(await api.POST('/api/v1/plantillas/{id}/corregir', { params: { path: { id } }, body: { respuestas } }))
        : exigir(
            await api.POST('/api/v1/examenes/oficiales/{id}/corregir', {
              params: { path: { id } },
              body: { respuestas, supuestosElegidos: local.elegidos },
            }),
          )
    },
    onSuccess: (r) => {
      // Las soluciones se colocan sobre las preguntas tal como se vieron (mismo orden de opciones)
      const porOrden = new Map((r.preguntas ?? []).map((p) => [p.orden, p.solucion]))
      actualizar((l) => ({
        ...l,
        elegidos: r.supuestosElegidos ?? l.elegidos,
        preguntas: l.preguntas.map((p) => ({ ...p, solucion: porOrden.get(p.orden) })),
        resultado: r.resultado,
      }))
      window.scrollTo({ top: 0 })
    },
  })

  const responder = useCallback(
    (orden: number, opcionId: number | null) => actualizar((l) => ({ ...l, respuestas: { ...l.respuestas, [orden]: opcionId } })),
    [actualizar],
  )
  const total = local.preguntas.length
  const respondidas = contarRespondidas(local.respuestas)

  return (
    <div className="space-y-5">
      <div className="sticky top-16 z-20 -mx-4 border-b border-borde bg-fondo/95 px-4 py-2 backdrop-blur">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
          <div className="min-w-0 flex-1">
            <h1 className="truncate text-lg font-bold">{local.titulo}</h1>
            <p className="text-xs text-texto-suave">{t('examenes.respondidas', { n: respondidas, total })}</p>
          </div>
          {!corregido && local.fin !== null && <CuentaAtras fin={local.fin} alAcabar={() => corregir.mutate()} />}
          <Boton variante="secundario" tamano="sm" onClick={() => setVerIndice((v) => !v)} aria-expanded={verIndice}>
            <Grid3x3 /> <span className="hidden sm:inline">{t('examenes.indice')}</span>
          </Boton>
          {!corregido && (
            <Boton tamano="sm" onClick={() => corregir.mutate()} disabled={corregir.isPending}>
              <CheckCircle2 /> {t('examenes.corregir')}
            </Boton>
          )}
        </div>
        {verIndice && (
          <div className="mt-2 max-h-[40vh] overflow-y-auto pb-1">
            <IndicePreguntas preguntas={local.preguntas} respuestas={local.respuestas} />
          </div>
        )}
        {corregir.error && <div className="mt-2"><ErrorOperacion error={corregir.error} /></div>}
      </div>

      {!usuario && (
        <Tarjeta className="flex items-start gap-3 text-sm">
          <Info aria-hidden className="mt-0.5 size-5 shrink-0 text-marca" />
          <p>
            {t('examenes.sinSesionAviso')}{' '}
            <Link to="/entrar" className="font-semibold text-marca underline">
              {t('nav.entrar')}
            </Link>
          </p>
        </Tarjeta>
      )}

      {local.resultado && (
        <ResultadoExamen resultado={local.resultado}>
          <div className="flex flex-wrap items-center gap-3 border-t border-borde pt-4">
            <Boton variante="secundario" tamano="sm" onClick={reiniciar}>
              {t('examenes.repetir')}
            </Boton>
            <label className="flex items-center gap-2 text-sm font-semibold">
              <input type="checkbox" className="size-5" checked={soloFalladas} onChange={(e) => setSoloFalladas(e.target.checked)} />
              {t('examenes.soloFalladas')}
            </label>
          </div>
        </ResultadoExamen>
      )}

      {!corregido && (local.supuestosAResolver ?? 0) > 0 && (
        <Tarjeta className="text-sm">{t('examenes.instruccionSupuestos', { count: local.supuestosAResolver ?? 1 })}</Tarjeta>
      )}

      <HojaExamen
        secciones={local.secciones}
        supuestosAResolver={local.supuestosAResolver}
        preguntas={local.preguntas}
        respuestas={local.respuestas}
        elegidos={local.elegidos}
        alResponder={corregido ? undefined : responder}
        alElegir={corregido ? undefined : (ids) => actualizar((l) => ({ ...l, elegidos: ids }))}
        soloFalladas={soloFalladas}
      />

      {!corregido && (
        <div className="flex justify-end">
          <Boton onClick={() => corregir.mutate()} disabled={corregir.isPending}>
            {t('examenes.corregir')}
          </Boton>
        </div>
      )}
    </div>
  )
}

function CuentaAtras({ fin, alAcabar }: { fin: number; alAcabar: () => void }) {
  const { t } = useTranslation()
  const [quedan, setQuedan] = useState(() => Math.max(0, Math.round((fin - Date.now()) / 1000)))
  const alAcabarRef = useRef(alAcabar)
  useEffect(() => {
    alAcabarRef.current = alAcabar
  }, [alAcabar])
  useEffect(() => {
    let acabado = false
    const intervalo = setInterval(() => {
      const s = Math.max(0, Math.round((fin - Date.now()) / 1000))
      setQuedan(s)
      if (s === 0 && !acabado) {
        acabado = true
        alAcabarRef.current()
      }
    }, 1000)
    return () => clearInterval(intervalo)
  }, [fin])
  return (
    <p className="inline-flex items-center gap-1.5 rounded-full bg-superficie-2 px-3 py-1 font-mono text-sm font-bold" aria-label={t('examenes.tiempoRestante', { tiempo: formatearTiempo(quedan) })}>
      <Timer aria-hidden className="size-4" />
      <span aria-hidden>{formatearTiempo(quedan)}</span>
    </p>
  )
}
