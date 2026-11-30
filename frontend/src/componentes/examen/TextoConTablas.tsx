import { useTranslation } from 'react-i18next'

import { bloques, urlImagen } from '@/lib/tablas'
import { cn } from '@/lib/utils'

/**
 * Enunciado de una sección o de un supuesto: párrafos, tablas e imágenes (capturas del cuestionario). Las tablas anchas se
 * desplazan en horizontal dentro de su caja (nunca la página entera).
 */
export function TextoConTablas({ texto, className }: { texto: string; className?: string }) {
  const { t } = useTranslation()
  return (
    <div className={cn('space-y-3 text-sm leading-relaxed', className)}>
      {bloques(texto).map((b, i) =>
        b.tipo === 'imagen' ? (
          <figure key={i}>
            <a href={urlImagen(b.clave)} target="_blank" rel="noopener noreferrer" title={t('examenes.imagenAmpliar')}>
              <img
                src={urlImagen(b.clave)}
                alt={b.texto}
                loading="lazy"
                className="max-h-[32rem] w-full rounded-xl border border-borde bg-white object-contain"
              />
            </a>
            <figcaption className="mt-1 text-xs text-texto-suave">{t('examenes.imagenAmpliar')}</figcaption>
          </figure>
        ) : b.tipo === 'parrafo' ? (
          <p key={i} className="whitespace-pre-line">
            {b.texto}
          </p>
        ) : (
          <div key={i} className="overflow-x-auto rounded-xl border border-borde">
            <table className="w-full border-collapse text-left text-xs sm:text-sm">
              <thead className="bg-superficie-2">
                <tr>
                  {b.filas[0]?.map((c, k) => (
                    <th key={k} scope="col" className="px-2 py-1.5 font-semibold">
                      {c}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {b.filas.slice(1).map((fila, f) => (
                  <tr key={f} className="border-t border-borde">
                    {fila.map((c, k) => (
                      <td key={k} className="whitespace-nowrap px-2 py-1">
                        {c}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ),
      )}
    </div>
  )
}
