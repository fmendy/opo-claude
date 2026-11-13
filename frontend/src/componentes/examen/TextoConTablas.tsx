import { bloques } from '@/lib/tablas'
import { cn } from '@/lib/utils'

/**
 * Enunciado de una sección o de un supuesto: párrafos y tablas. Las tablas anchas se
 * desplazan en horizontal dentro de su caja (nunca la página entera).
 */
export function TextoConTablas({ texto, className }: { texto: string; className?: string }) {
  return (
    <div className={cn('space-y-3 text-sm leading-relaxed', className)}>
      {bloques(texto).map((b, i) =>
        b.tipo === 'parrafo' ? (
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
