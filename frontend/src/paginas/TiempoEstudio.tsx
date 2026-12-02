import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Coffee, Pause, Play, RotateCcw, Square, Timer, Trash2 } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { useMisOposiciones } from '@/lib/misOposiciones'
import { zonaUsuario } from '@/lib/repaso'
import { DURACIONES_FOCO, guardarEstado, horas, leerEstado, reloj, restante, type EstadoTemporizador } from '@/lib/temporizador'
import { cn } from '@/lib/utils'

/**
 * Tiempo de estudio: temporizador por bloques (tipo Pomodoro) que anota cada bloque de estudio terminado,
 * sesiones añadidas a mano y las horas de cada día (estudio y preguntas).
 */
export function TiempoEstudio() {
  const { t } = useTranslation()
  const [parametros] = useSearchParams()
  const temaDeUrl = Number(parametros.get('tema')) || null
  const temas = useTemasMisOposiciones()
  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div>
        <h1 className="flex items-center gap-2 text-3xl font-extrabold">
          <Timer aria-hidden className="size-7 text-marca" /> {t('estudio.titulo')}
        </h1>
        <p className="text-texto-suave">{t('estudio.subtitulo')}</p>
      </div>
      <Temporizador temas={temas} temaInicial={temaDeUrl} />
      <AnotarAMano temas={temas} />
      <Resumen />
    </div>
  )
}

type TemaOpcion = { id: number; titulo: string }

/** Temas de mis oposiciones, para anotar qué se estudia. */
function useTemasMisOposiciones(): TemaOpcion[] {
  const mias = useMisOposiciones()
  const primera = mias.data?.[0]?.id ?? null
  const temas = useQuery({
    queryKey: ['temas', primera],
    enabled: primera !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones/{id}/temas', { params: { path: { id: primera! } } })),
  })
  return (temas.data ?? []).map((x) => ({ id: x.id!, titulo: `${x.orden}. ${x.titulo}` }))
}

function SelectorTema({ temas, valor, cambiar }: { temas: TemaOpcion[]; valor: number | null; cambiar: (id: number | null) => void }) {
  const { t } = useTranslation()
  return (
    <Campo etiqueta={t('estudio.tema')}>
      <Selector value={valor ?? ''} onChange={(e) => cambiar(e.target.value ? Number(e.target.value) : null)}>
        <option value="">{t('estudio.sinTema')}</option>
        {temas.map((x) => (
          <option key={x.id} value={x.id}>
            {x.titulo}
          </option>
        ))}
      </Selector>
    </Campo>
  )
}

function useRegistrar() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: async (s: { minutos: number; inicio?: string; origen: 'TEMPORIZADOR' | 'MANUAL'; temaId: number | null; nota: string }) =>
      exigir(
        await api.POST('/api/v1/sesiones-estudio', {
          body: { minutos: s.minutos, inicio: s.inicio, origen: s.origen, temaId: s.temaId ?? undefined, nota: s.nota.trim() || undefined },
        }),
      ),
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['resumen-estudio'] })
      void cliente.invalidateQueries({ queryKey: ['plan-estudio'] })
    },
  })
}

/** Bloques de estudio y descanso; al terminar uno de estudio se anota solo. */
function Temporizador({ temas, temaInicial }: { temas: TemaOpcion[]; temaInicial: number | null }) {
  const { t } = useTranslation()
  const [estado, setEstado] = useState<EstadoTemporizador>(() => {
    const e = leerEstado()
    return temaInicial ? { ...e, temaId: temaInicial } : e
  })
  const [ahora, setAhora] = useState(() => Date.now())
  const registrar = useRegistrar()
  const corriendo = estado.fin !== null
  const queda = restante(estado, ahora)

  const cambiar = (e: EstadoTemporizador) => {
    setEstado(e)
    guardarEstado(e)
  }

  // El intervalo lee el estado y la anotación más recientes sin volver a crearse
  const actual = useRef({ estado, registrar, t })
  useEffect(() => {
    actual.current = { estado, registrar, t }
  })

  useEffect(() => {
    if (!corriendo) return
    const intervalo = setInterval(() => {
      const ahora = Date.now()
      setAhora(ahora)
      const { estado: e, registrar: anotar, t: traducir } = actual.current
      if (e.fin === null || ahora < e.fin) return
      // Fin de fase: un bloque de estudio terminado se anota y empieza el descanso
      if (e.fase === 'FOCO') anotar.mutate({ minutos: e.focoMin, origen: 'TEMPORIZADOR', temaId: e.temaId, nota: e.nota })
      const siguiente: EstadoTemporizador = { ...e, fase: e.fase === 'FOCO' ? 'DESCANSO' : 'FOCO', fin: null, restanteMs: null }
      setEstado(siguiente)
      guardarEstado(siguiente)
      document.title = traducir(e.fase === 'FOCO' ? 'estudio.finFoco' : 'estudio.finDescanso')
    }, 500)
    return () => clearInterval(intervalo)
  }, [corriendo])

  const empezar = () => {
    document.title = 'Oposiciones'
    cambiar({ ...estado, fin: Date.now() + restante(estado, Date.now()), restanteMs: null })
  }
  const pausar = () => cambiar({ ...estado, fin: null, restanteMs: restante(estado, Date.now()) })
  const reiniciar = () => cambiar({ ...estado, fase: 'FOCO', fin: null, restanteMs: null })
  // Terminar antes de tiempo: se anota lo estudiado (si es al menos un minuto)
  const terminarYa = () => {
    const minutos = Math.floor((estado.focoMin * 60_000 - restante(estado, Date.now())) / 60_000)
    if (estado.fase === 'FOCO' && minutos >= 1) {
      registrar.mutate({ minutos, origen: 'TEMPORIZADOR', temaId: estado.temaId, nota: estado.nota })
    }
    reiniciar()
  }

  const total = (estado.fase === 'FOCO' ? estado.focoMin : estado.descansoMin) * 60_000
  return (
    <Tarjeta className={cn('space-y-4', estado.fase === 'DESCANSO' && 'border-acento')}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="flex items-center gap-2 text-lg font-bold">
          {estado.fase === 'FOCO' ? <Timer aria-hidden className="size-5 text-marca" /> : <Coffee aria-hidden className="size-5 text-acento" />}
          {t(estado.fase === 'FOCO' ? 'estudio.foco' : 'estudio.descanso')}
        </h2>
        {!corriendo && estado.restanteMs === null && estado.fase === 'FOCO' && (
          <div role="group" aria-label={t('estudio.duracion')} className="flex rounded-xl border border-borde bg-superficie p-1 text-sm">
            {DURACIONES_FOCO.map((m) => (
              <button
                key={m}
                type="button"
                aria-pressed={estado.focoMin === m}
                onClick={() => cambiar({ ...estado, focoMin: m })}
                className={cn('rounded-lg px-2.5 py-1 font-semibold', estado.focoMin === m ? 'bg-marca text-marca-contraste' : 'text-texto-suave')}
              >
                {m}
              </button>
            ))}
          </div>
        )}
      </div>
      <p className="text-center font-titulo text-7xl font-extrabold tabular-nums" aria-live="off">
        {reloj(queda)}
      </p>
      <div aria-hidden className="h-2 overflow-hidden rounded-full bg-superficie-2">
        <div className={cn('h-full rounded-full', estado.fase === 'FOCO' ? 'bg-marca' : 'bg-acento')} style={{ width: `${(1 - queda / total) * 100}%` }} />
      </div>
      <div className="flex flex-wrap justify-center gap-2">
        {corriendo ? (
          <Boton variante="secundario" onClick={pausar}>
            <Pause /> {t('estudio.pausar')}
          </Boton>
        ) : (
          <Boton onClick={empezar}>
            <Play /> {estado.restanteMs !== null ? t('estudio.seguir') : t('estudio.empezar')}
          </Boton>
        )}
        {estado.fase === 'FOCO' && (corriendo || estado.restanteMs !== null) && (
          <Boton variante="secundario" onClick={terminarYa}>
            <Square /> {t('estudio.terminarYa')}
          </Boton>
        )}
        <Boton variante="fantasma" onClick={reiniciar}>
          <RotateCcw /> {t('estudio.reiniciar')}
        </Boton>
      </div>
      {estado.fase === 'FOCO' && (
        <div className="grid gap-3 sm:grid-cols-2">
          <SelectorTema temas={temas} valor={estado.temaId} cambiar={(temaId) => cambiar({ ...estado, temaId })} />
          <Campo etiqueta={t('estudio.nota')}>
            <Entrada maxLength={200} value={estado.nota} onChange={(e) => cambiar({ ...estado, nota: e.target.value })} placeholder={t('estudio.notaEjemplo')} />
          </Campo>
        </div>
      )}
      {registrar.isSuccess && <p role="status" className="text-center text-sm text-acierto">{t('estudio.anotado', { minutos: registrar.variables?.minutos })}</p>}
      <ErrorOperacion error={registrar.error} />
      <p className="text-xs text-texto-suave">{t('estudio.ayudaTemporizador')}</p>
    </Tarjeta>
  )
}

/** Un rato de estudio sin el temporizador (por ejemplo, en la biblioteca). */
function AnotarAMano({ temas }: { temas: TemaOpcion[] }) {
  const { t } = useTranslation()
  // Fecha de hoy (AAAA-MM-DD) fijada al montar
  const [hoy] = useState(() => new Date().toLocaleDateString('sv'))
  const [minutos, setMinutos] = useState('60')
  const [fecha, setFecha] = useState(hoy)
  const [temaId, setTemaId] = useState<number | null>(null)
  const [nota, setNota] = useState('')
  const registrar = useRegistrar()
  return (
    <Tarjeta className="space-y-3">
      <h2 className="text-lg font-bold">{t('estudio.aMano')}</h2>
      <form
        className="space-y-3"
        onSubmit={(e) => {
          e.preventDefault()
          // Otro día: a las 9:00 de ese día; hoy: acaba ahora
          const inicio = fecha === hoy ? undefined : new Date(`${fecha}T09:00:00`).toISOString()
          registrar.mutate({ minutos: Number(minutos), inicio, origen: 'MANUAL', temaId, nota }, { onSuccess: () => setNota('') })
        }}
      >
        <div className="grid gap-3 sm:grid-cols-3">
          <Campo etiqueta={t('estudio.minutos')}>
            <Entrada type="number" min={1} max={720} required value={minutos} onChange={(e) => setMinutos(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('estudio.fecha')}>
            <Entrada type="date" required max={hoy} value={fecha} onChange={(e) => setFecha(e.target.value)} />
          </Campo>
          <SelectorTema temas={temas} valor={temaId} cambiar={setTemaId} />
        </div>
        <Campo etiqueta={t('estudio.nota')}>
          <Entrada maxLength={200} value={nota} onChange={(e) => setNota(e.target.value)} placeholder={t('estudio.notaEjemplo')} />
        </Campo>
        <ErrorOperacion error={registrar.error} />
        <div className="flex items-center gap-3">
          <Boton type="submit" tamano="sm" disabled={registrar.isPending}>
            {t('estudio.anotar')}
          </Boton>
          {registrar.isSuccess && <span role="status" className="text-sm text-acierto">{t('avisosTelegram.guardado')}</span>}
        </div>
      </form>
    </Tarjeta>
  )
}

/** Horas de cada día de las dos últimas semanas (estudio y preguntas) y las sesiones anotadas. */
function Resumen() {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const resumen = useQuery({
    queryKey: ['resumen-estudio'],
    queryFn: async () => exigir(await api.GET('/api/v1/sesiones-estudio/resumen', { params: { query: { dias: 14, zona: zonaUsuario() } } })),
  })
  const borrar = useMutation({
    mutationFn: async (id: number) => {
      const r = await api.DELETE('/api/v1/sesiones-estudio/{id}', { params: { path: { id } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => void cliente.invalidateQueries({ queryKey: ['resumen-estudio'] }),
  })
  const r = resumen.data
  if (!r) return <div aria-busy="true" className="h-48 animate-pulse rounded-tarjeta bg-superficie-2" />
  const dias = r.dias ?? []
  const maximo = Math.max(60, ...dias.map((d) => (d.minutosEstudio ?? 0) + (d.minutosRespondiendo ?? 0)))
  return (
    <Tarjeta className="space-y-4">
      <h2 className="text-lg font-bold">{t('estudio.tusHoras')}</h2>
      <dl className="grid grid-cols-3 gap-3 text-center">
        {(
          [
            ['hoy', r.minutosHoy],
            ['semana', r.minutosSemana],
            ['media', r.mediaDiaria],
          ] as const
        ).map(([k, v]) => (
          <div key={k}>
            <dt className="text-xs font-semibold text-texto-suave">{t(`estudio.totales.${k}`)}</dt>
            <dd className="font-titulo text-xl font-extrabold">{horas(v ?? 0)}</dd>
          </div>
        ))}
      </dl>
      <ul className="grid grid-cols-7 gap-1.5 text-center text-xs sm:grid-cols-14">
        {dias.map((d) => {
          const estudio = d.minutosEstudio ?? 0
          const preguntas = d.minutosRespondiendo ?? 0
          return (
            <li key={d.fecha} className="space-y-1">
              <div className="flex h-24 flex-col justify-end overflow-hidden rounded-lg bg-superficie-2" aria-hidden>
                <div className="w-full bg-acento" style={{ height: `${(preguntas / maximo) * 100}%` }} />
                <div className="w-full bg-marca" style={{ height: `${(estudio / maximo) * 100}%` }} />
              </div>
              <p className="font-semibold">{horas(estudio + preguntas)}</p>
              <p className="text-texto-suave">{new Date(`${d.fecha}T12:00:00`).toLocaleDateString('es-ES', { weekday: 'short', day: 'numeric' })}</p>
              <span className="sr-only">{t('estudio.desglose', { estudio: horas(estudio), preguntas: horas(preguntas) })}</span>
            </li>
          )
        })}
      </ul>
      <p className="flex flex-wrap gap-4 text-xs text-texto-suave">
        <span className="inline-flex items-center gap-1">
          <span aria-hidden className="size-3 rounded-sm bg-marca" /> {t('estudio.leyendaEstudio')}
        </span>
        <span className="inline-flex items-center gap-1">
          <span aria-hidden className="size-3 rounded-sm bg-acento" /> {t('estudio.leyendaPreguntas')}
        </span>
      </p>
      {(r.sesiones?.length ?? 0) > 0 && (
        <div className="space-y-2">
          <h3 className="font-semibold">{t('estudio.sesiones')}</h3>
          <ul className="divide-y divide-borde text-sm">
            {r.sesiones!.map((s) => (
              <li key={s.id} className="flex flex-wrap items-center gap-x-3 gap-y-1 py-2">
                <span className="font-semibold">{horas(s.minutos ?? 0)}</span>
                <span className="text-texto-suave">{new Date(s.inicio!).toLocaleString('es-ES', { dateStyle: 'short', timeStyle: 'short' })}</span>
                {s.temaTitulo && <span className="min-w-0 flex-1 truncate">{s.temaTitulo}</span>}
                {s.nota && <span className="text-texto-suave">«{s.nota}»</span>}
                <button
                  type="button"
                  onClick={() => borrar.mutate(s.id!)}
                  disabled={borrar.isPending}
                  className="ml-auto text-texto-suave hover:text-fallo"
                  aria-label={t('estudio.borrarSesion')}
                >
                  <Trash2 className="size-4" />
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
      <ErrorOperacion error={borrar.error} />
    </Tarjeta>
  )
}
