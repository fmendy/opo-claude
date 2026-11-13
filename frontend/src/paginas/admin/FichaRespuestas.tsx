import { useQuery } from '@tanstack/react-query'
import { Check } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { formatear } from '@/lib/formato'
import { cn } from '@/lib/utils'

/**
 * Respuestas registradas de una pregunta (plan §7.5): aciertos, fallos, blancos, dificultad
 * calculada y cuántas veces se eligió cada opción de la versión actual.
 */
export function FichaRespuestas({ preguntaId }: { preguntaId: number }) {
  const { t } = useTranslation()
  const ficha = useQuery({
    queryKey: ['pregunta', preguntaId, 'respuestas'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/preguntas/{id}/respuestas', { params: { path: { id: preguntaId } } })),
  })
  if (ficha.isPending) return null
  if (ficha.isError) return <Tarjeta className="text-sm text-fallo">{ficha.error.message}</Tarjeta>
  const f = ficha.data
  const total = f.respuestas ?? 0
  const maximo = Math.max(1, ...(f.opciones ?? []).map((o) => o.elegida ?? 0))
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-bold">{t('dificultad.respuestas')}</h2>
        <Etiqueta>{t(`dificultad.niveles.${f.dificultad}`)}</Etiqueta>
      </div>
      {total === 0 ? (
        <p className="text-sm text-texto-suave">{t('dificultad.sinRespuestas')}</p>
      ) : (
        <>
          <p className="text-sm">
            {t('dificultad.resumenRespuestas', {
              count: total,
              porcentaje: formatear(f.porcentajeAcierto ?? 0),
              aciertos: f.aciertos,
              fallos: f.fallos,
              blancos: f.blancos,
            })}
          </p>
          <ul className="space-y-2">
            {f.opciones?.map((o) => (
              <li key={o.opcionId} className="space-y-1 text-sm">
                <div className="flex justify-between gap-2">
                  <span className={cn('flex items-center gap-1', o.correcta && 'font-semibold text-acierto')}>
                    {o.correcta && <Check aria-hidden className="size-4" />}
                    {o.texto}
                    {o.correcta && <span className="sr-only"> ({t('examenes.opcionCorrecta')})</span>}
                    {o.opcionId === f.masElegidaId && (
                      <>
                        {' '}
                        <Etiqueta className="bg-acento/20">{t('dificultad.masElegida')}</Etiqueta>
                      </>
                    )}
                  </span>
                  <span className="shrink-0 font-semibold">{o.elegida}</span>
                </div>
                <div className="h-2 overflow-hidden rounded-full bg-superficie-2" aria-hidden>
                  <div className={cn('h-full rounded-full', o.correcta ? 'bg-acierto' : 'bg-fallo')} style={{ width: `${((o.elegida ?? 0) / maximo) * 100}%` }} />
                </div>
              </li>
            ))}
          </ul>
          {(f.otrasVersiones ?? 0) > 0 && <p className="text-xs text-texto-suave">{t('dificultad.otrasVersiones', { count: f.otrasVersiones })}</p>}
        </>
      )}
      <p className="text-xs text-texto-suave">
        {f.fechaCalculo
          ? t('dificultad.ultimoCalculo', { fecha: new Date(f.fechaCalculo).toLocaleString('es-ES') })
          : t('dificultad.nuncaCalculada', { count: f.minimoRespuestas })}
      </p>
    </Tarjeta>
  )
}
