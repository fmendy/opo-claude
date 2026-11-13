import { ChevronDown, Search } from 'lucide-react'
import { useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { cn } from '@/lib/utils'

export interface ElementoSeleccion {
  id: number
  nombre: string
  /** Agrupa la lista (p. ej. el bloque del temario). */
  grupo?: string
}

/** Por encima de estos elementos se muestra el buscador. */
const CON_BUSCADOR = 8

/**
 * Selección múltiple plegable: cerrada solo ocupa una línea con el número de elegidos;
 * abierta muestra un buscador (si hay muchos) y una lista con casillas, agrupada si los
 * elementos traen grupo.
 */
export function ListaSeleccion({
  titulo,
  elementos,
  elegidos,
  cambiar,
  textoVacio,
}: {
  titulo: string
  /** Lo que se muestra sin nada elegido (por defecto «Todos», como filtro). */
  textoVacio?: string
  elementos: ElementoSeleccion[]
  elegidos: number[]
  cambiar: (ids: number[]) => void
}) {
  const { t } = useTranslation()
  const id = useId()
  const [abierta, setAbierta] = useState(false)
  const [texto, setTexto] = useState('')
  const filtro = normalizar(texto.trim())
  const visibles = filtro ? elementos.filter((e) => normalizar(e.nombre).includes(filtro)) : elementos
  const grupos = agrupar(visibles)
  const nombresElegidos = elementos.filter((e) => elegidos.includes(e.id)).map((e) => e.nombre)

  const alternar = (x: number) => cambiar(elegidos.includes(x) ? elegidos.filter((y) => y !== x) : [...elegidos, x])

  return (
    <div className="rounded-xl border border-borde">
      <button
        type="button"
        aria-expanded={abierta}
        aria-controls={id}
        onClick={() => setAbierta((v) => !v)}
        className="flex w-full items-center gap-2 px-3 py-2.5 text-left text-sm"
      >
        <span className="font-semibold">{titulo}</span>
        <span className="min-w-0 flex-1 truncate text-texto-suave" title={nombresElegidos.join(' · ')}>
          {elegidos.length === 0 ? (textoVacio ?? t('seleccion.todos')) : nombresElegidos.length === 1 ? nombresElegidos[0] : t('seleccion.elegidos', { count: elegidos.length })}
        </span>
        <ChevronDown aria-hidden className={cn('size-4 shrink-0 transition-transform', abierta && 'rotate-180')} />
      </button>
      {abierta && (
        <div id={id} className="space-y-2 border-t border-borde p-2">
          <div className="flex flex-wrap items-center gap-2">
            {elementos.length > CON_BUSCADOR && (
              <label className="relative min-w-0 flex-1 basis-40">
                <Search aria-hidden className="absolute left-2.5 top-2 size-4 text-texto-suave" />
                <input
                  value={texto}
                  onChange={(e) => setTexto(e.target.value)}
                  placeholder={t('seleccion.buscar')}
                  aria-label={t('seleccion.buscarEn', { titulo })}
                  className="h-8 w-full rounded-lg border border-borde bg-superficie pl-8 pr-2 text-sm"
                />
              </label>
            )}
            {elegidos.length > 0 && (
              <button type="button" onClick={() => cambiar([])} className="text-xs font-semibold text-marca underline">
                {t('seleccion.quitarTodos')}
              </button>
            )}
          </div>
          <div className="max-h-56 overflow-y-auto">
            {grupos.map(([grupo, lista]) => (
              <fieldset key={grupo ?? ''} className="mb-1">
                {grupo && <legend className="px-2 pb-0.5 pt-1.5 text-xs font-semibold uppercase tracking-wide text-texto-suave">{grupo}</legend>}
                {lista.map((e) => (
                  <label key={e.id} className="flex cursor-pointer items-start gap-2 rounded-lg px-2 py-1 text-sm hover:bg-superficie-2">
                    <input
                      type="checkbox"
                      checked={elegidos.includes(e.id)}
                      onChange={() => alternar(e.id)}
                      className="mt-0.5 size-4 shrink-0 accent-[var(--marca)]"
                    />
                    <span>{e.nombre}</span>
                  </label>
                ))}
              </fieldset>
            ))}
            {visibles.length === 0 && <p className="px-2 py-1 text-sm text-texto-suave">{t('seleccion.sinCoincidencias')}</p>}
          </div>
        </div>
      )}
    </div>
  )
}

function normalizar(s: string) {
  return s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
}

function agrupar(elementos: ElementoSeleccion[]): [string | undefined, ElementoSeleccion[]][] {
  const mapa = new Map<string | undefined, ElementoSeleccion[]>()
  for (const e of elementos) mapa.set(e.grupo, [...(mapa.get(e.grupo) ?? []), e])
  return [...mapa.entries()]
}
