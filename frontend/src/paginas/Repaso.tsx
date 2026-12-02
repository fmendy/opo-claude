import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, BookmarkCheck, CalendarCheck, Gauge, Hourglass, PartyPopper, RotateCcw, XCircle } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, ErrorApi, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { AccionesPersonales } from '@/componentes/AccionesPersonales'
import { ElegirMotivo } from '@/componentes/ElegirMotivo'
import { FormularioReporte } from '@/componentes/FormularioReporte'
import { TarjetaPregunta, type Correccion } from '@/componentes/TarjetaPregunta'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Casilla, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { aCorreccion, INTERVALOS_CAJA, zonaUsuario } from '@/lib/repaso'

type Modo = 'HOY' | 'FALLADAS' | 'MARCADAS' | 'LENTAS'
type PreguntaRepaso = components['schemas']['PreguntaRepaso']

/**
 * Repaso con repetición espaciada (plan §7.5): lo que toca hoy y las falladas. Cada respuesta
 * mueve la pregunta de caja (un fallo la devuelve a la 1; un acierto la sube).
 */
export function Repaso() {
  const { t } = useTranslation()
  const [modo, setModo] = useState<Modo | null>(null)
  const [oposicionId, setOposicionId] = useState<number | null>(null)
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-3xl font-extrabold">{t('repaso.titulo')}</h1>
          <p className="text-texto-suave">{t('repaso.subtitulo')}</p>
        </div>
        <label className="w-full text-sm font-semibold sm:w-72">
          {t('practicar.oposicion')}
          <Selector className="mt-1" value={oposicionId ?? ''} onChange={(e) => setOposicionId(e.target.value ? Number(e.target.value) : null)}>
            <option value="">{t('practicar.todas')}</option>
            {oposiciones.data?.contenido?.map((o) => (
              <option key={o.id} value={o.id}>
                {o.titulo}
              </option>
            ))}
          </Selector>
        </label>
      </div>
      {modo ? (
        <Sesion key={`${modo}-${oposicionId}`} modo={modo} oposicionId={oposicionId} salir={() => setModo(null)} />
      ) : (
        <Resumen empezar={setModo} />
      )}
    </div>
  )
}

function Resumen({ empezar }: { empezar: (m: Modo) => void }) {
  const { t } = useTranslation()
  const resumen = useQuery({
    queryKey: ['repaso', 'hoy'],
    queryFn: async () => exigir(await api.GET('/api/v1/repaso/hoy', { params: { query: { zona: zonaUsuario() } } })),
  })
  if (resumen.isPending) return <div aria-busy="true" aria-label={t('comun.cargando')} className="h-64 animate-pulse rounded-tarjeta bg-superficie-2" />
  if (resumen.isError) return <ErrorOperacion error={resumen.error} />
  const r = resumen.data
  const cajas = r.cajas ?? []
  const maxCaja = Math.max(1, ...cajas)
  const maxDia = Math.max(1, ...(r.proximosDias ?? []).map((d) => d.preguntas ?? 0))

  if ((r.total ?? 0) === 0 && (r.marcadas ?? 0) === 0) {
    return <Tarjeta className="text-texto-suave">{t('repaso.vacio')}</Tarjeta>
  }
  return (
    <div className="space-y-6">
      <div className="grid gap-4 sm:grid-cols-2">
        <Tarjeta className="flex flex-col gap-3">
          <p className="flex items-center gap-2 font-semibold text-texto-suave">
            <CalendarCheck aria-hidden className="size-5 text-marca" /> {t('repaso.hoyToca')}
          </p>
          <p className="font-titulo text-5xl font-extrabold">{r.pendientesHoy}</p>
          {r.limiteDiario ? (
            <p className="text-xs text-texto-suave">
              {t('repaso.limiteHoy', { hechas: r.hechasHoy ?? 0, limite: r.limiteDiario })}
              {r.diasParaPonerseAlDia ? ` ${t('repaso.alDiaEn', { count: r.diasParaPonerseAlDia })}` : ''}
            </p>
          ) : (
            (r.hechasHoy ?? 0) > 0 && <p className="text-xs text-texto-suave">{t('repaso.hechasHoy', { count: r.hechasHoy })}</p>
          )}
          <Boton onClick={() => empezar('HOY')} disabled={(r.pendientesHoy ?? 0) === 0} className="mt-auto">
            {(r.pendientesHoy ?? 0) > 0 ? t('repaso.empezar') : t('repaso.alDia')}
          </Boton>
        </Tarjeta>
        <Tarjeta className="flex flex-col gap-3">
          <p className="flex items-center gap-2 font-semibold text-texto-suave">
            <XCircle aria-hidden className="size-5 text-fallo" /> {t('repaso.misFalladas')}
          </p>
          <p className="font-titulo text-5xl font-extrabold">{r.falladas}</p>
          <Boton variante="secundario" onClick={() => empezar('FALLADAS')} disabled={(r.falladas ?? 0) === 0} className="mt-auto">
            <RotateCcw /> {t('repaso.repasarFalladas')}
          </Boton>
        </Tarjeta>
        <Tarjeta className="flex flex-col gap-3">
          <p className="flex items-center gap-2 font-semibold text-texto-suave">
            <BookmarkCheck aria-hidden className="size-5 text-acento" /> {t('repaso.misMarcadas')}
          </p>
          <p className="font-titulo text-5xl font-extrabold">{r.marcadas}</p>
          <Boton variante="secundario" onClick={() => empezar('MARCADAS')} disabled={(r.marcadas ?? 0) === 0} className="mt-auto">
            {t('repaso.repasarMarcadas')}
          </Boton>
        </Tarjeta>
        <Tarjeta className="flex flex-col gap-3">
          <p className="flex items-center gap-2 font-semibold text-texto-suave">
            <Hourglass aria-hidden className="size-5 text-marca" /> {t('repaso.lentas')}
          </p>
          <p className="font-titulo text-5xl font-extrabold">{r.lentas ?? 0}</p>
          <p className="text-xs text-texto-suave">
            {r.tiempoMedioMs ? t('repaso.lentasAyuda', { segundos: Math.round(r.tiempoMedioMs / 1000) }) : t('repaso.lentasSinTiempo')}
          </p>
          <Boton variante="secundario" onClick={() => empezar('LENTAS')} disabled={(r.lentas ?? 0) === 0} className="mt-auto">
            {t('repaso.repasarLentas')}
          </Boton>
        </Tarjeta>
      </div>
      <p className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
        <Link to="/repaso/guardadas" className="font-semibold text-marca underline">
          {t('repaso.verGuardadas')}
        </Link>
        <Link to="/repaso/errores" className="font-semibold text-marca underline">
          {t('cuaderno.titulo')}
        </Link>
        <Link to="/examenes/crear?origen=FALLADAS" className="font-semibold text-marca underline">
          {t('repaso.examenFalladas')}
        </Link>
      </p>

      <Tarjeta className="space-y-3">
        <h2 className="font-bold">{t('repaso.cajas')}</h2>
        <p className="text-sm text-texto-suave">{t('repaso.cajasAyuda')}</p>
        <ul className="space-y-2">
          {cajas.map((n, i) => (
            <li key={i} className="grid grid-cols-[7rem_1fr_3rem] items-center gap-2 text-sm">
              <span>
                {t('repaso.caja', { n: i + 1 })}{' '}
                <span className="text-xs text-texto-suave">({t('repaso.cadaDias', { count: INTERVALOS_CAJA[i] })})</span>
              </span>
              <span className="h-3 overflow-hidden rounded-full bg-superficie-2" aria-hidden>
                <span className="block h-full rounded-full bg-marca" style={{ width: `${(n / maxCaja) * 100}%` }} />
              </span>
              <span className="text-right font-semibold">{n}</span>
            </li>
          ))}
        </ul>
      </Tarjeta>

      <Tarjeta className="space-y-3">
        <h2 className="font-bold">{t('repaso.proximosDias')}</h2>
        <ul className="grid grid-cols-7 gap-1.5 text-center text-xs">
          {r.proximosDias?.map((d) => (
            <li key={d.fecha} className="space-y-1">
              <div className="flex h-20 items-end justify-center rounded-lg bg-superficie-2" aria-hidden>
                <div className="w-full rounded-lg bg-acento" style={{ height: `${((d.preguntas ?? 0) / maxDia) * 100}%` }} />
              </div>
              <p className="font-semibold">{d.preguntas}</p>
              <p className="text-texto-suave">
                {new Date(`${d.fecha}T12:00:00`).toLocaleDateString('es-ES', { weekday: 'short', day: 'numeric' })}
              </p>
            </li>
          ))}
        </ul>
      </Tarjeta>

      <AjustesRepaso />
    </div>
  )
}

/** Tope diario del repaso y si solo entran los fallos: para quien responde cientos de preguntas al día. */
function AjustesRepaso() {
  const cliente = useQueryClient()
  const prefs = useQuery({ queryKey: ['repaso', 'preferencias'], queryFn: async () => exigir(await api.GET('/api/v1/repaso/preferencias')) })
  if (!prefs.data) return null
  return (
    <FormularioAjustes
      key={`${prefs.data.limiteDiario}-${prefs.data.soloFallos}`}
      inicial={prefs.data}
      alGuardar={() => void cliente.invalidateQueries({ queryKey: ['repaso'] })}
    />
  )
}

function FormularioAjustes({ inicial, alGuardar }: { inicial: { limiteDiario?: number; soloFallos?: boolean }; alGuardar: () => void }) {
  const { t } = useTranslation()
  const [limite, setLimite] = useState(inicial.limiteDiario ? String(inicial.limiteDiario) : '')
  const [soloFallos, setSoloFallos] = useState(inicial.soloFallos ?? false)
  const guardar = useMutation({
    mutationFn: async () =>
      exigir(await api.PUT('/api/v1/repaso/preferencias', { body: { limiteDiario: limite ? Number(limite) : undefined, soloFallos } })),
    onSuccess: alGuardar,
  })
  return (
    <Tarjeta className="space-y-3">
      <h2 className="flex items-center gap-2 font-bold">
        <Gauge aria-hidden className="size-5 text-marca" /> {t('repaso.ajustes.titulo')}
      </h2>
      <form
        className="space-y-3"
        onSubmit={(e) => {
          e.preventDefault()
          guardar.mutate()
        }}
      >
        <Campo etiqueta={t('repaso.ajustes.limite')} ayuda={t('repaso.ajustes.limiteAyuda')}>
          <Entrada type="number" min={1} max={1000} value={limite} onChange={(e) => setLimite(e.target.value)} className="max-w-32" />
        </Campo>
        <Casilla etiqueta={t('repaso.ajustes.soloFallos')} checked={soloFallos} onChange={(e) => setSoloFallos(e.target.checked)} />
        <p className="text-xs text-texto-suave">{t('repaso.ajustes.soloFallosAyuda')}</p>
        <ErrorOperacion error={guardar.error} />
        <div className="flex items-center gap-3">
          <Boton type="submit" tamano="sm" disabled={guardar.isPending}>
            {t('repaso.ajustes.guardar')}
          </Boton>
          {guardar.isSuccess && <span role="status" className="text-sm text-acierto">{t('avisosTelegram.guardado')}</span>}
        </div>
      </form>
    </Tarjeta>
  )
}

function Sesion({ modo, oposicionId, salir }: { modo: Modo; oposicionId: number | null; salir: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const vistas = useRef<number[]>([])
  const [actual, setActual] = useState<PreguntaRepaso | null>(null)
  const [ronda, setRonda] = useState(0)
  const [falloEn, setFalloEn] = useState<number | null>(null)
  const [hechas, setHechas] = useState(0)
  const [aciertos, setAciertos] = useState(0)
  // Al llegar al tope diario, el usuario puede seguir igualmente
  const ignorarLimite = useRef(false)

  const pedir = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/repaso/siguiente', {
          body: { modo, oposicionId: oposicionId ?? undefined, excluirIds: vistas.current.slice(-200), zona: zonaUsuario(), ignorarLimite: ignorarLimite.current },
        }),
      ),
    onSuccess: (p) => {
      setActual(p)
      setRonda((r) => r + 1)
    },
  })
  const { mutate } = pedir
  const siguiente = useCallback(() => mutate(), [mutate])
  // Primera pregunta al empezar la sesión
  useEffect(() => {
    mutate()
  }, [mutate])

  async function corregir(opcionId: number | null, dudosa: boolean): Promise<Correccion> {
    const p = actual!.pregunta!
    const c = exigir(
      await api.POST('/api/v1/preguntas/{id}/corregir', {
        params: { path: { id: p.id! } },
        body: { versionId: p.versionId!, opcionId: opcionId ?? undefined, origen: 'REPASO', dudosa },
      }),
    )
    vistas.current.push(p.id!)
    setHechas((n) => n + 1)
    if (c.correcta) setAciertos((n) => n + 1)
    else if (c.correcta === false) setFalloEn(ronda)
    void cliente.invalidateQueries({ queryKey: ['repaso'] })
    void cliente.invalidateQueries({ queryKey: ['estadisticas'] })
    return aCorreccion(c, t)
  }

  const terminado = pedir.error instanceof ErrorApi && pedir.error.problema.codigo === 'sin-preguntas'
  const enElTope = pedir.error instanceof ErrorApi && pedir.error.problema.codigo === 'limite-diario'
  const pregunta = actual?.pregunta

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Boton variante="fantasma" tamano="sm" onClick={salir}>
          <ArrowLeft /> {t('repaso.volver')}
        </Boton>
        <p className="text-sm text-texto-suave" role="status">
          {t('repaso.progreso', { hechas, aciertos })}
        </p>
      </div>
      {terminado ? (
        <Tarjeta className="space-y-3 text-center">
          <PartyPopper aria-hidden className="mx-auto size-10 text-acento" />
          <p className="text-lg font-bold">{t(`repaso.terminado_${modo}`)}</p>
          {hechas > 0 && <p className="text-texto-suave">{t('repaso.resumenSesion', { hechas, aciertos })}</p>}
          <Boton onClick={salir}>{t('repaso.volver')}</Boton>
        </Tarjeta>
      ) : enElTope ? (
        <Tarjeta className="space-y-3 text-center">
          <PartyPopper aria-hidden className="mx-auto size-10 text-acento" />
          <p className="text-lg font-bold">{t('repaso.topeAlcanzado')}</p>
          <p className="text-texto-suave">{pedir.error?.message}</p>
          <div className="flex flex-wrap justify-center gap-2">
            <Boton onClick={salir}>{t('repaso.volver')}</Boton>
            <Boton
              variante="secundario"
              onClick={() => {
                ignorarLimite.current = true
                mutate()
              }}
            >
              {t('repaso.seguirIgualmente')}
            </Boton>
          </div>
        </Tarjeta>
      ) : pedir.isError ? (
        <ErrorOperacion error={pedir.error} />
      ) : pregunta ? (
        <>
          <div className="flex flex-wrap items-center gap-2 text-sm">
            <Etiqueta>{t('repaso.caja', { n: actual.caja })}</Etiqueta>
            <span className="text-texto-suave">{t('repaso.quedan', { count: actual.pendientes ?? 0 })}</span>
          </div>
          <TarjetaPregunta
            key={ronda}
            enunciado={pregunta.enunciado!}
            opciones={(pregunta.opciones ?? []).map((o) => ({ id: o.id!, texto: o.texto! }))}
            metadatos={{
              dificultad: pregunta.dificultad ? t(`dificultad.niveles.${pregunta.dificultad}`) : undefined,
              oposiciones: (pregunta.oposiciones ?? []).map((o) => o.nombre!),
              temas: (pregunta.temas ?? []).map((tm) => tm.titulo!),
              categorias: (pregunta.categorias ?? []).map((c) => c.nombre!),
            }}
            aviso={pregunta.revisionVigencia ? t('practicar.avisoVigencia') : undefined}
            corregir={corregir}
            alSiguiente={siguiente}
            permiteDudar
          />
          {falloEn === ronda && <ElegirMotivo key={`motivo-${ronda}`} preguntaId={pregunta.id!} />}
          <AccionesPersonales key={`personal-${ronda}`} preguntaId={pregunta.id!} />
          <FormularioReporte key={`reporte-${ronda}`} preguntaId={pregunta.id!} versionId={pregunta.versionId!} />
        </>
      ) : (
        <div aria-busy="true" aria-label={t('comun.cargando')} className="h-80 animate-pulse rounded-tarjeta bg-superficie-2" />
      )}
    </div>
  )
}
