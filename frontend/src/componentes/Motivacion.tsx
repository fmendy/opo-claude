import { Award, Flame } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { porcentaje, type Progreso } from '@/lib/progreso'
import { cn } from '@/lib/utils'

/** Barra de progreso accesible. */
export function Barra({ valor, total, etiqueta, clase }: { valor: number; total: number; etiqueta: string; clase?: string }) {
  const p = porcentaje(valor, total)
  return (
    <div
      role="progressbar"
      aria-label={etiqueta}
      aria-valuemin={0}
      aria-valuemax={total}
      aria-valuenow={Math.min(valor, total)}
      className="h-2 overflow-hidden rounded-full bg-superficie-2"
    >
      <div className={cn('h-full rounded-full bg-marca transition-[width]', clase)} style={{ width: `${p}%` }} />
    </div>
  )
}

/**
 * Racha, objetivo de hoy y los últimos 7 días (plan §9). No pinta nada si el usuario ha
 * desactivado la motivación. Anuncia las medallas recién conseguidas.
 */
export function TarjetaRacha({ progreso, enlace = false }: { progreso: Progreso; enlace?: boolean }) {
  const { t } = useTranslation()
  if (!progreso.preferencias?.activa) return null
  const racha = progreso.racha ?? 0
  const hoy = progreso.hoy ?? 0
  const objetivo = progreso.preferencias.objetivoDiario ?? 20
  const cumplido = hoy >= objetivo
  const nuevas = (progreso.medallas ?? []).filter((m) => m.nueva)

  return (
    <Tarjeta className="space-y-4">
      {nuevas.length > 0 && (
        <p role="status" className="flex items-center gap-2 rounded-xl bg-acento/15 px-3 py-2 text-sm font-semibold">
          <Award aria-hidden className="size-5 shrink-0 text-acento" />{' '}
          {t('progreso.nuevas', { count: nuevas.length, nombres: nuevas.map((m) => t(`progreso.medallas.${m.codigo}.nombre`)).join(', ') })}
        </p>
      )}
      <div className="flex flex-wrap items-center gap-4">
        <div className={cn('flex size-14 shrink-0 items-center justify-center rounded-2xl', racha > 0 ? 'bg-acento/15' : 'bg-superficie-2')}>
          <Flame aria-hidden className={cn('size-8', racha > 0 ? 'text-acento' : 'text-texto-suave')} />
        </div>
        <div className="min-w-0 flex-1">
          <p className="font-titulo text-xl font-extrabold">{racha > 0 ? t('progreso.racha', { count: racha }) : t('progreso.sinRacha')}</p>
          <p className="text-sm text-texto-suave">
            {progreso.rachaEnRiesgo
              ? t('progreso.enRiesgo')
              : t('progreso.mejorRacha', { count: progreso.mejorRacha ?? 0 })}
          </p>
        </div>
        {enlace && (
          <span className="flex flex-col items-end gap-1">
            <Link to="/progreso" className="text-sm font-semibold text-marca">
              {t('progreso.verMedallas')}
            </Link>
            <Link to="/estudio" className="text-sm font-semibold text-marca">
              {t('estudio.enlace')}
            </Link>
          </span>
        )}
      </div>

      <div className="space-y-1">
        <div className="flex justify-between gap-2 text-sm">
          <span className="font-semibold">{t('progreso.objetivoHoy')}</span>
          <span className={cn('tabular-nums', cumplido && 'font-semibold text-acierto')}>
            {cumplido ? t('progreso.objetivoCumplido', { hoy, objetivo }) : t('progreso.deObjetivo', { hoy, objetivo })}
          </span>
        </div>
        <Barra valor={hoy} total={objetivo} etiqueta={t('progreso.objetivoHoy')} clase={cumplido ? 'bg-acierto' : undefined} />
      </div>

      <ol className="grid grid-cols-7 gap-1 text-center text-xs" aria-label={t('progreso.ultimosDias')}>
        {(progreso.semana ?? []).map((d) => {
          const fecha = new Date(`${d.fecha}T12:00:00`)
          const estado = d.objetivoCumplido ? t('progreso.diaCumplido') : (d.respuestas ?? 0) > 0 ? t('progreso.diaEstudiado') : t('progreso.diaSinEstudiar')
          return (
            <li key={d.fecha} className="space-y-1">
              <span aria-hidden className="block text-texto-suave">
                {fecha.toLocaleDateString('es-ES', { weekday: 'narrow' })}
              </span>
              <span
                aria-hidden
                className={cn(
                  'mx-auto block size-6 rounded-full border-2',
                  d.objetivoCumplido ? 'border-acierto bg-acierto' : (d.respuestas ?? 0) > 0 ? 'border-acento bg-acento/40' : 'border-borde',
                )}
              />
              <span className="sr-only">
                {fecha.toLocaleDateString('es-ES', { weekday: 'long', day: 'numeric' })}:{' '}
                {estado}, {t('progreso.respuestas', { count: d.respuestas ?? 0 })}
              </span>
            </li>
          )
        })}
      </ol>
    </Tarjeta>
  )
}
