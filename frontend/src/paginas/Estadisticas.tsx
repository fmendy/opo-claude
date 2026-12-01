import { useQuery } from '@tanstack/react-query'
import { ChartLine, Shuffle } from 'lucide-react'
import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Grafico, type OpcionesGrafico } from '@/componentes/Grafico'
import { useColoresGrafico } from '@/lib/colores'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { formatear } from '@/lib/formato'
import { cn } from '@/lib/utils'
import { TarjetaDudas } from './estadisticas/Dudas'
import { ListaGrupos } from './estadisticas/ListaGrupos'

type Punto = components['schemas']['Punto']
type Agrupacion = 'DIA' | 'SEMANA' | 'MES'
type Dimension = 'categorias' | 'temas' | 'oposiciones'

const PERIODOS = {
  '7': { dias: 7, agrupacion: 'DIA' },
  '30': { dias: 30, agrupacion: 'DIA' },
  '90': { dias: 90, agrupacion: 'SEMANA' },
  todo: { dias: null, agrupacion: 'MES' },
} as const satisfies Record<string, { dias: number | null; agrupacion: Agrupacion }>
type Periodo = keyof typeof PERIODOS

/** Zona horaria del navegador: el servidor corta los días en ella. */
const ZONA = Intl.DateTimeFormat().resolvedOptions().timeZone

/** Inicio del día local de hace `dias - 1` días, en ISO. Estable durante todo el día (clave de caché). */
function desdeHace(dias: number | null): string | undefined {
  if (dias === null) return undefined
  const d = new Date()
  d.setHours(0, 0, 0, 0)
  d.setDate(d.getDate() - (dias - 1))
  return d.toISOString()
}

/** Mis estadísticas (plan §7.3): resumen, evolución y fortalezas y debilidades. */
export function Estadisticas() {
  const { t } = useTranslation()
  const [periodo, setPeriodo] = useState<Periodo>('30')
  const [oposicionId, setOposicionId] = useState<number | null>(null)
  const [dimension, setDimension] = useState<Dimension>('categorias')

  const { agrupacion, dias } = PERIODOS[periodo]
  const desde = useMemo(() => desdeHace(dias), [dias])
  const filtro = { desde, oposicionId: oposicionId ?? undefined }

  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const resumen = useQuery({
    queryKey: ['estadisticas', 'resumen', filtro],
    queryFn: async () => exigir(await api.GET('/api/v1/estadisticas/resumen', { params: { query: filtro } })),
  })
  const evolucion = useQuery({
    queryKey: ['estadisticas', 'evolucion', filtro, agrupacion],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/estadisticas/evolucion', { params: { query: { ...filtro, agrupacion, zona: ZONA } } })),
  })
  const grupos = useQuery({
    queryKey: ['estadisticas', dimension, filtro],
    queryFn: async () => {
      if (dimension === 'oposiciones') {
        return exigir(await api.GET('/api/v1/estadisticas/oposiciones', { params: { query: { desde } } }))
      }
      const ruta = dimension === 'temas' ? '/api/v1/estadisticas/temas' : '/api/v1/estadisticas/categorias'
      return exigir(await api.GET(ruta, { params: { query: filtro } }))
    },
  })

  const cifras = resumen.data?.cifras
  const media = resumen.data?.media
  const sinRespuestas = resumen.isSuccess && (cifras?.respuestas ?? 0) === 0

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <h1 className="text-3xl font-extrabold">{t('nav.estadisticas')}</h1>

      {/* Filtros: una sola fila encima de todo */}
      <div className="flex flex-wrap items-center gap-3">
        <div role="group" aria-label={t('estadisticas.periodo')} className="flex rounded-xl border border-borde bg-superficie p-1">
          {(Object.keys(PERIODOS) as Periodo[]).map((p) => (
            <button
              key={p}
              type="button"
              aria-pressed={periodo === p}
              onClick={() => setPeriodo(p)}
              className={cn(
                'rounded-lg px-3 py-1.5 text-sm font-semibold transition-colors',
                periodo === p ? 'bg-marca text-marca-contraste' : 'text-texto-suave hover:bg-superficie-2',
              )}
            >
              {t(`estadisticas.periodos.${p}`)}
            </button>
          ))}
        </div>
        <label className="flex items-center gap-2 text-sm font-semibold">
          <span className="sr-only">{t('practicar.oposicion')}</span>
          <select
            value={oposicionId ?? ''}
            onChange={(e) => setOposicionId(e.target.value ? Number(e.target.value) : null)}
            className="h-10 rounded-xl border border-borde bg-superficie px-3 font-normal"
          >
            <option value="">{t('estadisticas.todasOposiciones')}</option>
            {oposiciones.data?.contenido?.map((o) => (
              <option key={o.id} value={o.id}>
                {o.titulo}
              </option>
            ))}
          </select>
        </label>
      </div>

      {resumen.isError ? (
        <Tarjeta className="text-fallo">{t('estadisticas.error')}</Tarjeta>
      ) : sinRespuestas ? (
        <Tarjeta className="space-y-3 text-center">
          <ChartLine aria-hidden className="mx-auto size-10 text-marca" />
          <p className="font-semibold">{t('estadisticas.vacio')}</p>
          <Link
            to="/practicar"
            className="inline-flex items-center gap-2 rounded-xl bg-marca px-4 py-2 font-semibold text-marca-contraste"
          >
            <Shuffle aria-hidden className="size-4" /> {t('inicio.preguntaAleatoria')}
          </Link>
        </Tarjeta>
      ) : (
        <>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            <Cifra
              titulo={t('estadisticas.acierto')}
              valor={cifras?.porcentajeAcierto != null ? `${formatear(cifras.porcentajeAcierto)} %` : '—'}
              detalle={
                media
                  ? t('estadisticas.mediaUsuarios', { valor: formatear(media.porcentajeAcierto!) })
                  : t('estadisticas.sinMedia')
              }
              cargando={resumen.isPending}
            />
            <Cifra
              titulo={t('estadisticas.respuestas')}
              valor={formatear(cifras?.respuestas ?? 0)}
              detalle={t('estadisticas.desglose', {
                aciertos: cifras?.aciertos ?? 0,
                fallos: cifras?.fallos ?? 0,
                blancos: cifras?.blancos ?? 0,
              })}
              cargando={resumen.isPending}
            />
            <Cifra
              titulo={t('estadisticas.tiempoMedio')}
              valor={cifras?.tiempoMedioMs != null ? `${formatear(cifras.tiempoMedioMs / 1000)} s` : '—'}
              detalle={t('estadisticas.porPregunta')}
              cargando={resumen.isPending}
            />
            <Cifra
              titulo={t('estadisticas.preguntasDistintas')}
              valor={formatear(resumen.data?.preguntasDistintas ?? 0)}
              detalle={t('estadisticas.distintas')}
              cargando={resumen.isPending}
            />
          </div>

          <Tarjeta className="space-y-3">
            <h2 className="text-lg font-bold">{t('estadisticas.evolucion')}</h2>
            {evolucion.data ? (
              <Evolucion puntos={evolucion.data.puntos ?? []} agrupacion={agrupacion} />
            ) : (
              <div aria-busy="true" className="h-56 animate-pulse rounded-xl bg-superficie-2" />
            )}
          </Tarjeta>

          <Tarjeta className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-lg font-bold">{t('estadisticas.fortalezas')}</h2>
              <div role="tablist" aria-label={t('estadisticas.agruparPor')} className="flex gap-1 text-sm">
                {(['categorias', 'temas', 'oposiciones'] as Dimension[]).map((d) => (
                  <button
                    key={d}
                    type="button"
                    role="tab"
                    aria-selected={dimension === d}
                    onClick={() => setDimension(d)}
                    className={cn(
                      'rounded-full border px-3 py-1 font-semibold',
                      dimension === d ? 'border-marca bg-marca-suave text-texto' : 'border-borde text-texto-suave',
                    )}
                  >
                    {t(`estadisticas.dimensiones.${d}`)}
                  </button>
                ))}
              </div>
            </div>
            {grupos.data ? (
              <ListaGrupos grupos={grupos.data} dimension={dimension} />
            ) : (
              <div aria-busy="true" className="h-40 animate-pulse rounded-xl bg-superficie-2" />
            )}
          </Tarjeta>

          <TarjetaDudas desde={desde} oposicionId={oposicionId} />
        </>
      )}
    </div>
  )
}

function Cifra({ titulo, valor, detalle, cargando }: { titulo: string; valor: string; detalle: string; cargando: boolean }) {
  return (
    <Tarjeta className="space-y-1 p-4 sm:p-4">
      <p className="text-sm font-semibold text-texto-suave">{titulo}</p>
      {cargando ? (
        <div className="h-8 w-16 animate-pulse rounded bg-superficie-2" />
      ) : (
        <p className="font-titulo text-3xl font-extrabold tabular-nums">{valor}</p>
      )}
      <p className="text-xs text-texto-suave">{detalle}</p>
    </Tarjeta>
  )
}

function etiquetaPeriodo(inicio: string, agrupacion: Agrupacion): string {
  const [a = 1970, m = 1, d = 1] = inicio.split('-').map(Number)
  const fecha = new Date(a, m - 1, d)
  return agrupacion === 'MES'
    ? fecha.toLocaleDateString('es-ES', { month: 'short', year: 'numeric' })
    : fecha.toLocaleDateString('es-ES', { day: 'numeric', month: 'short' })
}

/** Porcentaje de acierto por periodo (una serie, un eje) y su tabla equivalente. */
function Evolucion({ puntos, agrupacion }: { puntos: Punto[]; agrupacion: Agrupacion }) {
  const { t } = useTranslation()
  const colores = useColoresGrafico()

  const opciones = useMemo<OpcionesGrafico>(() => {
    const { marca, textoSuave: suave, borde, superficie, texto } = colores
    return {
      aria: { enabled: false },
      animation: false,
      grid: { left: 8, right: 16, top: 16, bottom: 8, containLabel: true },
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'line', lineStyle: { color: borde } },
        backgroundColor: superficie,
        borderColor: borde,
        textStyle: { color: texto },
        formatter: (params: { dataIndex: number }[]) => {
          const p = puntos[params[0]?.dataIndex ?? -1]
          if (!p) return ''
          const c = p.cifras!
          const pct = c.porcentajeAcierto != null ? `${formatear(c.porcentajeAcierto)} %` : '—'
          return `<strong>${etiquetaPeriodo(p.inicio!, agrupacion)}</strong><br/>${t('estadisticas.acierto')}: ${pct}<br/>${t('estadisticas.respuestas')}: ${c.respuestas}`
        },
      },
      xAxis: {
        type: 'category',
        data: puntos.map((p) => etiquetaPeriodo(p.inicio!, agrupacion)),
        axisLine: { lineStyle: { color: borde } },
        axisTick: { show: false },
        axisLabel: { color: suave },
      },
      yAxis: {
        type: 'value',
        min: 0,
        max: 100,
        interval: 25,
        axisLabel: { color: suave, formatter: '{value} %' },
        splitLine: { lineStyle: { color: borde, opacity: 0.6 } },
      },
      series: [
        {
          type: 'line',
          name: t('estadisticas.acierto'),
          data: puntos.map((p) => p.cifras?.porcentajeAcierto ?? null),
          connectNulls: true,
          lineStyle: { width: 2, color: marca },
          itemStyle: { color: marca, borderColor: superficie, borderWidth: 2 },
          symbol: 'circle',
          symbolSize: 8,
          showSymbol: puntos.length <= 31,
        },
      ],
    }
  }, [puntos, agrupacion, t, colores])

  const conDatos = puntos.filter((p) => (p.cifras?.respuestas ?? 0) > 0)

  return (
    <>
      <Grafico opciones={opciones} etiqueta={t('estadisticas.graficoEvolucion')} className="h-56 w-full" />
      <details className="text-sm">
        <summary className="cursor-pointer font-semibold text-marca">{t('estadisticas.verTabla')}</summary>
        <div className="mt-2 overflow-x-auto">
          <table className="w-full text-left tabular-nums">
            <thead className="text-texto-suave">
              <tr>
                <th className="py-1 pr-3 font-semibold">{t('estadisticas.periodo')}</th>
                <th className="py-1 pr-3 font-semibold">{t('estadisticas.respuestas')}</th>
                <th className="py-1 font-semibold">{t('estadisticas.acierto')}</th>
              </tr>
            </thead>
            <tbody>
              {conDatos.map((p) => (
                <tr key={p.inicio} className="border-t border-borde">
                  <td className="py-1 pr-3">{etiquetaPeriodo(p.inicio!, agrupacion)}</td>
                  <td className="py-1 pr-3">{p.cifras!.respuestas}</td>
                  <td className="py-1">{formatear(p.cifras!.porcentajeAcierto!)} %</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </>
  )
}
