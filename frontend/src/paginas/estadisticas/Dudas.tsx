import { useQuery } from '@tanstack/react-query'
import { HelpCircle } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { formatearPuntos } from '@/lib/examenes'
import { formatear } from '@/lib/formato'
import { cn } from '@/lib/utils'

type Calibracion = components['schemas']['Calibracion']

/**
 * Cuánto acierta el usuario cuando está seguro y cuando marca «Dudo» y, con la puntuación del último
 * ejercicio oficial de la oposición elegida, si le compensa contestar las dudosas o dejarlas en blanco.
 */
export function TarjetaDudas({ desde, oposicionId }: { desde?: string; oposicionId: number | null }) {
  const { t } = useTranslation()
  const filtro = { desde, oposicionId: oposicionId ?? undefined }
  const consulta = useQuery({
    queryKey: ['estadisticas', 'seguridad', filtro],
    queryFn: async () => exigir(await api.GET('/api/v1/estadisticas/seguridad', { params: { query: filtro } })),
  })
  const d = consulta.data
  const sinMarcas = !!d && (d.dudosas?.respuestas ?? 0) === 0
  return (
    <Tarjeta id="dudas" className="scroll-mt-20 space-y-4">
      <h2 className="flex items-center gap-2 text-lg font-bold">
        <HelpCircle aria-hidden className="size-5 text-acento" /> {t('estadisticas.dudas.titulo')}
      </h2>
      {!d ? (
        <div aria-busy="true" className="h-24 animate-pulse rounded-xl bg-superficie-2" />
      ) : sinMarcas ? (
        <p className="text-sm text-texto-suave">{t('estadisticas.dudas.comoMarcar')}</p>
      ) : (
        <>
          <dl className="grid gap-3 sm:grid-cols-2">
            <Barra etiqueta={t('estadisticas.dudas.seguro')} c={d.seguras} clase="bg-marca" />
            <Barra etiqueta={t('estadisticas.dudas.dudando')} c={d.dudosas} clase="bg-acento" />
          </dl>
          {d.puntuacion ? (
            <div className="space-y-1 text-sm">
              <p>
                {t('estadisticas.dudas.umbral', {
                  examen: d.puntuacion.examen,
                  acierto: formatearPuntos(d.puntuacion.puntosAcierto),
                  fallo: formatearPuntos(d.puntuacion.puntosFallo),
                  umbral: formatear(d.puntuacion.umbral ?? 0),
                })}
              </p>
              <p
                className={cn(
                  'font-bold',
                  d.recomendacion === 'CONTESTAR' && 'text-acierto',
                  d.recomendacion === 'DEJAR_EN_BLANCO' && 'text-fallo',
                )}
              >
                {t(`estadisticas.dudas.recomendacion.${d.recomendacion ?? 'POCOS_DATOS'}`, {
                  minimo: d.minimoDudosas,
                  faltan: Math.max(0, (d.minimoDudosas ?? 0) - (d.dudosas?.respuestas ?? 0)),
                })}
              </p>
            </div>
          ) : (
            <p className="text-sm text-texto-suave">
              {oposicionId === null ? t('estadisticas.dudas.eligeOposicion') : t('estadisticas.dudas.sinEjercicio')}
            </p>
          )}
        </>
      )}
    </Tarjeta>
  )
}

function Barra({ etiqueta, c, clase }: { etiqueta: string; c?: Calibracion; clase: string }) {
  const { t } = useTranslation()
  const porcentaje = c?.porcentajeAcierto
  return (
    <div className="space-y-1">
      <dt className="text-sm font-semibold text-texto-suave">{etiqueta}</dt>
      <dd className="space-y-1">
        <p className="font-titulo text-2xl font-extrabold tabular-nums">
          {porcentaje != null ? `${formatear(porcentaje)} %` : '—'}{' '}
          <span className="text-xs font-normal text-texto-suave">
            {t('estadisticas.dudas.respuestas', { count: c?.respuestas ?? 0 })}
          </span>
        </p>
        <div aria-hidden className="h-2 overflow-hidden rounded-full bg-superficie-2">
          <div className={cn('h-full rounded-full', clase)} style={{ width: `${porcentaje ?? 0}%` }} />
        </div>
      </dd>
    </div>
  )
}
