import { ChevronDown } from 'lucide-react'
import { Popover } from 'radix-ui'
import { type MouseEvent, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Etiqueta } from '@/componentes/ui/tarjeta'

export interface Metadatos {
  /** Nivel de dificultad ya traducido (p. ej. «Difícil»). */
  dificultad?: string
  oposiciones?: string[]
  temas?: string[]
  categorias?: string[]
}

/**
 * Oposiciones, temas y categorías de una pregunta en poco espacio: si hay pocos se muestran
 * tal cual; si no, una etiqueta con el número que despliega la lista al pulsarla o al pasar
 * el ratón por encima. Las oposiciones se agrupan con más de una; temas y categorías, con
 * más de tres.
 */
export function MetadatosPregunta({ metadatos }: { metadatos: Metadatos }) {
  const { t } = useTranslation()
  const grupos = [
    { clave: 'oposiciones', elementos: metadatos.oposiciones ?? [], maximo: 1 },
    { clave: 'temas', elementos: metadatos.temas ?? [], maximo: 3 },
    { clave: 'categorias', elementos: metadatos.categorias ?? [], maximo: 3 },
  ].filter((g) => g.elementos.length > 0)
  if (grupos.length === 0 && !metadatos.dificultad) return null

  return (
    <div className="flex flex-wrap items-center gap-2" aria-label={t('metadatos.etiqueta')}>
      {metadatos.dificultad && <Etiqueta className="bg-superficie-2">{t('metadatos.dificultad', { nivel: metadatos.dificultad })}</Etiqueta>}
      {grupos.map((g) =>
        g.elementos.length > g.maximo ? (
          <Desplegable key={g.clave} titulo={t(`metadatos.${g.clave}`, { count: g.elementos.length })} elementos={g.elementos} />
        ) : (
          g.elementos.map((e) => <Etiqueta key={g.clave + e}>{e}</Etiqueta>)
        ),
      )}
    </div>
  )
}

function Desplegable({ titulo, elementos }: { titulo: string; elementos: string[] }) {
  const [abierto, setAbierto] = useState(false)
  // Abierto con un clic, se queda fijo hasta otro clic, Escape o pulsar fuera; con el ratón
  // encima se abre y se cierra al salir (con un pequeño retardo para llegar a la lista).
  const fijado = useRef(false)
  const cierre = useRef<ReturnType<typeof setTimeout> | null>(null)
  const entrar = () => {
    if (cierre.current) clearTimeout(cierre.current)
    setAbierto(true)
  }
  const salir = () => {
    if (!fijado.current) cierre.current = setTimeout(() => setAbierto(false), 150)
  }
  const pulsar = (e: MouseEvent) => {
    // Sin el conmutador de Radix: si ya estaba abierto por el ratón, el clic lo fija
    e.preventDefault()
    if (fijado.current) {
      fijado.current = false
      setAbierto(false)
    } else {
      fijado.current = true
      setAbierto(true)
    }
  }
  const cambiar = (v: boolean) => {
    if (!v) fijado.current = false
    setAbierto(v)
  }

  return (
    <Popover.Root open={abierto} onOpenChange={cambiar}>
      <Popover.Trigger asChild>
        <button
          type="button"
          onClick={pulsar}
          onMouseEnter={entrar}
          onMouseLeave={salir}
          className="inline-flex items-center gap-1 rounded-full bg-marca-suave px-2.5 py-0.5 text-xs font-semibold text-texto hover:ring-2 hover:ring-marca/30"
        >
          {titulo}
          <ChevronDown aria-hidden className="size-3.5" />
        </button>
      </Popover.Trigger>
      <Popover.Portal>
        <Popover.Content
          side="top"
          align="start"
          sideOffset={6}
          onMouseEnter={entrar}
          onMouseLeave={salir}
          className="z-50 max-h-64 max-w-xs overflow-y-auto rounded-xl border border-borde bg-superficie p-3 text-sm shadow-tarjeta"
        >
          <ul className="list-disc space-y-1 pl-4">
            {elementos.map((e) => (
              <li key={e}>{e}</li>
            ))}
          </ul>
        </Popover.Content>
      </Popover.Portal>
    </Popover.Root>
  )
}
