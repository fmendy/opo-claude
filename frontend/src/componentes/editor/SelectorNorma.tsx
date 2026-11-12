import { useQuery } from '@tanstack/react-query'
import { useDeferredValue, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { Entrada } from '@/componentes/ui/formulario'

export interface NormaElegida {
  id: number
  titulo: string
}

/** Buscador de normas: escribe parte del título o el identificador del BOE y elige. */
export function SelectorNorma({ valor, cambiar }: { valor: NormaElegida | null; cambiar: (n: NormaElegida | null) => void }) {
  const { t } = useTranslation()
  const [texto, setTexto] = useState('')
  const [abierto, setAbierto] = useState(false)
  const diferido = useDeferredValue(texto)
  const resultados = useQuery({
    queryKey: ['normas', diferido],
    enabled: abierto,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/normas', { params: { query: { texto: diferido || undefined, tamano: 15 } } })),
  })

  if (valor) {
    return (
      <div className="flex items-center gap-2 rounded-xl border border-borde px-3 py-2 text-sm font-normal">
        <span className="flex-1">{valor.titulo}</span>
        <button type="button" className="font-semibold text-marca underline" onClick={() => cambiar(null)}>
          {t('editor.cambiar')}
        </button>
      </div>
    )
  }
  return (
    <div className="relative">
      <Entrada
        value={texto}
        placeholder={t('editor.buscarNorma')}
        aria-label={t('editor.buscarNorma')}
        onChange={(e) => setTexto(e.target.value)}
        onFocus={() => setAbierto(true)}
        onBlur={() => setTimeout(() => setAbierto(false), 150)}
      />
      {abierto && (resultados.data?.contenido?.length ?? 0) > 0 && (
        <ul className="absolute z-20 mt-1 max-h-56 w-full overflow-y-auto rounded-xl border border-borde bg-superficie p-1 shadow-tarjeta">
          {resultados.data!.contenido!.map((n) => (
            <li key={n.id}>
              <button
                type="button"
                className="block w-full rounded-lg px-2 py-1.5 text-left text-sm font-normal hover:bg-superficie-2"
                onMouseDown={(e) => e.preventDefault()}
                onClick={() => {
                  cambiar({ id: n.id!, titulo: n.titulo! })
                  setTexto('')
                }}
              >
                {n.titulo}
                {n.identificadorBoe && <span className="block text-xs text-texto-suave">{n.identificadorBoe}</span>}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
