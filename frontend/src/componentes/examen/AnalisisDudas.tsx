import { HelpCircle } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { formatearNota, type AnalisisDudas as Analisis } from '@/lib/examenes'


/**
 * Qué pasó con las preguntas marcadas con «Dudo» y qué nota habría salido dejándolas en blanco:
 * enseña al opositor si le compensó arriesgar.
 */
export function AnalisisDudas({ analisis, nota }: { analisis: Analisis; nota: number }) {
  const { t } = useTranslation()
  const sin = analisis.notaSinDudosas ?? 0
  const diferencia = Math.round((nota - sin) * 10000) / 10000
  const conclusion = diferencia > 0 ? 'compenso' : diferencia < 0 ? 'noCompenso' : 'igual'
  return (
    <div className="flex gap-3 rounded-2xl border border-acento/40 bg-acento/10 p-3 text-sm">
      <HelpCircle aria-hidden className="mt-0.5 size-5 shrink-0 text-acento" />
      <div className="space-y-1">
        <p className="font-bold">
          {t('examenes.dudas.resumen', {
            count: analisis.dudosas ?? 0,
            acertadas: analisis.acertadas ?? 0,
            falladas: analisis.falladas ?? 0,
          })}
        </p>
        <p>
          {t('examenes.dudas.sinDudosas', { nota: formatearNota(sin) })}{' '}
          {t(`examenes.dudas.${conclusion}`, { puntos: formatearNota(Math.abs(diferencia)) })}
        </p>
        <p className="text-xs">
          <Link to="/estadisticas#dudas" className="font-semibold text-marca underline">
            {t('examenes.dudas.verEstadisticas')}
          </Link>
        </p>
      </div>
    </div>
  )
}
