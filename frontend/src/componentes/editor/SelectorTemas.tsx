import { useQuery } from '@tanstack/react-query'
import { ChevronRight, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { Selector } from '@/componentes/ui/formulario'

export interface TemaElegido {
  id: number
  titulo: string
  oposicion: string
}

/**
 * Elegir temas de una o varias oposiciones: los elegidos arriba (se quitan con la X) y,
 * debajo, el temario de la oposición seleccionada con una casilla por tema.
 */
export function SelectorTemas({
  seleccionados,
  cambiar,
  maximo = 20,
}: {
  seleccionados: TemaElegido[]
  cambiar: (temas: TemaElegido[]) => void
  maximo?: number
}) {
  const { t } = useTranslation()
  const [oposicionId, setOposicionId] = useState<number | null>(null)
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const temario = useQuery({
    queryKey: ['temas', oposicionId],
    enabled: oposicionId !== null,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/oposiciones/{id}/temas', { params: { path: { id: oposicionId! } } })),
  })
  const titulo = oposiciones.data?.contenido?.find((o) => o.id === oposicionId)?.titulo ?? ''
  const elegidos = new Set(seleccionados.map((s) => s.id))

  function alternar(id: number, tituloTema: string) {
    if (elegidos.has(id)) cambiar(seleccionados.filter((s) => s.id !== id))
    else if (seleccionados.length < maximo) cambiar([...seleccionados, { id, titulo: tituloTema, oposicion: titulo }])
  }

  return (
    <div className="space-y-3">
      {seleccionados.length > 0 ? (
        // Una línea plegable por oposición: con muchos temas no llena la pantalla
        <div className="space-y-1" aria-label={t('editor.temasElegidos')}>
          {[...agruparPorOposicion(seleccionados)].map(([oposicion, temas]) => (
            <details key={oposicion} className="group rounded-xl border border-borde">
              <summary className="flex cursor-pointer list-none items-center gap-2 px-3 py-2 text-sm font-normal">
                <ChevronRight aria-hidden className="size-4 shrink-0 transition-transform group-open:rotate-90" />
                <span className="min-w-0 flex-1 truncate">{oposicion || t('editor.sinOposicion')}</span>
                <span className="shrink-0 rounded-full bg-marca-suave px-2 py-0.5 text-xs font-semibold">
                  {t('metadatos.temas', { count: temas.length })}
                </span>
              </summary>
              <ul className="flex flex-wrap gap-2 border-t border-borde p-2">
                {temas.map((s) => (
                  <li key={s.id} className="inline-flex max-w-full items-center gap-1 rounded-full bg-marca-suave py-0.5 pl-3 pr-1 text-xs font-normal">
                    <span className="truncate" title={s.titulo}>
                      {s.titulo}
                    </span>
                    <button
                      type="button"
                      onClick={() => cambiar(seleccionados.filter((x) => x.id !== s.id))}
                      aria-label={t('editor.quitar', { nombre: s.titulo })}
                      className="rounded-full p-0.5 hover:bg-superficie"
                    >
                      <X className="size-3.5" />
                    </button>
                  </li>
                ))}
              </ul>
            </details>
          ))}
        </div>
      ) : (
        <p className="text-xs font-normal text-texto-suave">{t('editor.sinTemas')}</p>
      )}
      <Selector
        aria-label={t('editor.oposicionParaTemas')}
        value={oposicionId ?? ''}
        onChange={(e) => setOposicionId(e.target.value ? Number(e.target.value) : null)}
      >
        <option value="">{t('editor.eligeOposicion')}</option>
        {oposiciones.data?.contenido?.map((o) => (
          <option key={o.id} value={o.id}>
            {o.titulo}
          </option>
        ))}
      </Selector>
      {oposicionId !== null && (
        <div className="max-h-60 space-y-1 overflow-y-auto rounded-xl border border-borde p-2">
          {temario.data?.map((tm) => (
            <label key={tm.id} className="flex cursor-pointer items-start gap-2 rounded-lg px-2 py-1 text-sm font-normal hover:bg-superficie-2">
              <input
                type="checkbox"
                className="mt-0.5 size-4 shrink-0 accent-[var(--marca)]"
                checked={elegidos.has(tm.id!)}
                disabled={!elegidos.has(tm.id!) && seleccionados.length >= maximo}
                onChange={() => alternar(tm.id!, tm.titulo!)}
              />
              <span>
                <span className="tabular-nums text-texto-suave">{tm.orden}.</span> {tm.titulo}
              </span>
            </label>
          ))}
          {temario.data?.length === 0 && <p className="p-2 text-sm text-texto-suave">{t('editor.temarioVacio')}</p>}
        </div>
      )}
    </div>
  )
}

function agruparPorOposicion(temas: TemaElegido[]): Map<string, TemaElegido[]> {
  const grupos = new Map<string, TemaElegido[]>()
  for (const tm of temas) grupos.set(tm.oposicion, [...(grupos.get(tm.oposicion) ?? []), tm])
  return grupos
}
