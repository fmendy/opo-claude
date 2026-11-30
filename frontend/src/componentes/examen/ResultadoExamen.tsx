import { CircleCheck, CircleX } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { formatearNota, formatearTiempo, type Resultado } from '@/lib/examenes'
import { cn } from '@/lib/utils'

/** Nota del examen con aciertos, fallos y blancos, y el desglose por sección. */
export function ResultadoExamen({ resultado, children }: { resultado: Resultado; children?: ReactNode }) {
  const { t } = useTranslation()
  const nota = resultado.nota ?? 0
  const maxima = resultado.notaMaxima ?? 0
  const porcentaje = maxima > 0 ? Math.max(0, Math.min(100, (nota / maxima) * 100)) : 0
  const secciones = resultado.secciones ?? []
  const conMinimas = secciones.some((s) => s.notaMinima !== undefined && s.notaMinima !== null)
  return (
    <Tarjeta className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-sm font-semibold text-texto-suave">{t('examenes.tuNota')}</p>
          <p className="font-titulo text-5xl font-extrabold">
            {formatearNota(nota)} <span className="text-2xl font-bold text-texto-suave">/ {formatearNota(maxima)}</span>
          </p>
        </div>
        <dl className="grid grid-cols-3 gap-3 text-center sm:gap-5">
          <Cifra etiqueta={t('examenes.aciertos')} valor={resultado.aciertos ?? 0} clase="text-acierto" />
          <Cifra etiqueta={t('examenes.fallos')} valor={resultado.fallos ?? 0} clase="text-fallo" />
          <Cifra etiqueta={t('examenes.blancos')} valor={resultado.blancos ?? 0} clase="text-texto-suave" />
        </dl>
      </div>
      <div
        role="progressbar"
        aria-label={t('examenes.porcentajeNota')}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={Math.round(porcentaje)}
        className="h-3 overflow-hidden rounded-full bg-superficie-2"
      >
        <div className="h-full rounded-full bg-marca" style={{ width: `${porcentaje}%` }} />
      </div>
      <NotaDeCorte resultado={resultado} />
      {resultado.tiempoUsadoSeg !== undefined && resultado.tiempoUsadoSeg !== null && (
        <p className="text-sm text-texto-suave">{t('examenes.tiempoUsado', { tiempo: formatearTiempo(resultado.tiempoUsadoSeg) })}</p>
      )}
      {secciones.length > 1 && (
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <caption className="sr-only">{t('examenes.porSeccion')}</caption>
            <thead>
              <tr className="text-left text-texto-suave">
                <th scope="col" className="py-1 pr-2 font-semibold">{t('examenes.seccion')}</th>
                <th scope="col" className="px-2 py-1 text-right font-semibold">{t('examenes.aciertos')}</th>
                <th scope="col" className="px-2 py-1 text-right font-semibold">{t('examenes.fallos')}</th>
                <th scope="col" className="px-2 py-1 text-right font-semibold">{t('examenes.blancos')}</th>
                <th scope="col" className="py-1 pl-2 text-right font-semibold">{t('examenes.nota')}</th>
                {conMinimas && <th scope="col" className="py-1 pl-2 text-right font-semibold">{t('examenes.minimo')}</th>}
              </tr>
            </thead>
            <tbody>
              {secciones.map((s) => (
                <tr key={s.seccionId} className={cn('border-t border-borde', !s.evaluada && 'text-texto-suave')}>
                  <th scope="row" className="py-1.5 pr-2 text-left font-normal">
                    {s.titulo}
                    {!s.evaluada && (
                      <>
                        {' '}
                        <span className="text-xs">({t('examenes.noEvaluado')})</span>
                      </>
                    )}
                  </th>
                  <td className="px-2 text-right">{s.evaluada ? s.aciertos : '—'}</td>
                  <td className="px-2 text-right">{s.evaluada ? s.fallos : '—'}</td>
                  <td className="px-2 text-right">{s.evaluada ? s.blancos : '—'}</td>
                  <td className="pl-2 text-right font-semibold">{s.evaluada ? formatearNota(s.nota) : '—'}</td>
                  {conMinimas && (
                    <td className={cn('pl-2 text-right', s.superada === true && 'text-acierto', s.superada === false && 'font-semibold text-fallo')}>
                      {s.notaMinima !== undefined && s.notaMinima !== null ? formatearNota(s.notaMinima) : '—'}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {children}
    </Tarjeta>
  )
}

/** Si con esta nota se habría superado el ejercicio, según las notas mínimas publicadas (si las hay). */
function NotaDeCorte({ resultado }: { resultado: Resultado }) {
  const { t } = useTranslation()
  if (resultado.superado === undefined || resultado.superado === null) return null
  const nota = resultado.nota ?? 0
  const minima = resultado.notaMinima
  const partes = (resultado.secciones ?? []).filter((s) => s.superada !== undefined && s.superada !== null)
  const Icono = resultado.superado ? CircleCheck : CircleX
  return (
    <div className={cn('flex gap-3 rounded-2xl border p-3 text-sm', resultado.superado ? 'border-acierto/40 bg-acierto-suave' : 'border-fallo/40 bg-fallo-suave')}>
      <Icono aria-hidden className={cn('mt-0.5 size-5 shrink-0', resultado.superado ? 'text-acierto' : 'text-fallo')} />
      <div className="space-y-1">
        <p className="font-bold">{resultado.superado ? t('examenes.corte.superado') : t('examenes.corte.noSuperado')}</p>
        {minima !== undefined && minima !== null && (
          <p>
            {t('examenes.corte.minimoExamen', { minima: formatearNota(minima), nota: formatearNota(nota) })}
            {nota < minima && <> {t('examenes.corte.faltan', { puntos: formatearNota(minima - nota) })}</>}
          </p>
        )}
        {partes.length > 0 && (
          <ul>
            {partes.map((s) => (
              <li key={s.seccionId}>
                {t('examenes.corte.minimoSeccion', { seccion: s.titulo, minima: formatearNota(s.notaMinima), nota: formatearNota(s.nota) })}
              </li>
            ))}
          </ul>
        )}
        <p className="text-xs text-texto-suave">{t('examenes.corte.aviso')}</p>
      </div>
    </div>
  )
}

function Cifra({ etiqueta, valor, clase }: { etiqueta: string; valor: number; clase: string }) {
  return (
    <div>
      <dt className="text-xs font-semibold text-texto-suave">{etiqueta}</dt>
      <dd className={cn('font-titulo text-2xl font-bold', clase)}>{valor}</dd>
    </div>
  )
}
