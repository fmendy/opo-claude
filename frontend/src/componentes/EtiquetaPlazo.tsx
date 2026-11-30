import { CalendarClock } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { estadoPlazo, fechaLarga } from '@/lib/plazos'
import { cn } from '@/lib/utils'

/** Estado del plazo de solicitud de una convocatoria («Plazo abierto: quedan 5 días»). */
export function EtiquetaPlazo({ inicio, fin, className }: { inicio?: string | null; fin?: string | null; className?: string }) {
  const { t } = useTranslation()
  const e = estadoPlazo(inicio, fin)
  if (!e) return null
  const texto =
    e.tipo === 'proximo'
      ? t('plazo.proximo', { fecha: fechaLarga(e.inicio), count: e.dias })
      : e.tipo === 'abierto'
        ? e.dias === 0
          ? t('plazo.ultimoDia')
          : t('plazo.abierto', { fecha: fechaLarga(e.fin), count: e.dias })
        : e.tipo === 'abiertoSinFin'
          ? t('plazo.abiertoSinFin', { fecha: fechaLarga(e.inicio) })
          : t('plazo.cerrado')
  const abierto = e.tipo === 'abierto' || e.tipo === 'abiertoSinFin'
  return (
    <p
      className={cn(
        'inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-semibold',
        abierto ? 'bg-acierto-suave' : e.tipo === 'proximo' ? 'bg-marca-suave' : 'bg-superficie-2 text-texto-suave',
        className,
      )}
    >
      <CalendarClock aria-hidden className="size-3.5" /> {texto}
    </p>
  )
}
