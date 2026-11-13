import { useQuery } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { useDeferredValue, useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { claseCampo, Entrada } from '@/componentes/ui/formulario'
import { cn } from '@/lib/utils'

export interface PreguntaElegida {
  id: number
  enunciado: string
}

/**
 * Busca preguntas por el texto del enunciado (o por su número) mientras se escribe y deja
 * elegir una de la lista para añadirla a una plantilla fija.
 */
export function BuscadorPreguntas({
  soloPublicas,
  excluir,
  anadir,
}: {
  soloPublicas: boolean
  excluir: number[]
  anadir: (p: PreguntaElegida) => void
}) {
  const { t } = useTranslation()
  const idLista = useId()
  const [texto, setTexto] = useState('')
  const [elegida, setElegida] = useState('')
  const diferido = useDeferredValue(texto.trim())
  const buscable = diferido.length >= 3 || /^\d+$/.test(diferido)
  const resultados = useQuery({
    queryKey: ['preguntas', 'buscar', diferido, soloPublicas],
    enabled: buscable,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/preguntas/buscar', { params: { query: { texto: diferido, soloPublicas } } })),
  })
  const opciones = (resultados.data ?? []).filter((p) => !excluir.includes(p.id!))
  // La lista muestra siempre una opción marcada: si no se ha elegido otra, es la primera
  const actual = opciones.some((p) => String(p.id) === elegida) ? elegida : String(opciones[0]?.id ?? '')

  const confirmar = (id = actual) => {
    const p = opciones.find((x) => String(x.id) === id)
    if (!p) return
    anadir({ id: p.id!, enunciado: p.enunciado ?? '' })
    setElegida('')
  }

  return (
    <div className="space-y-2">
      <label className="block space-y-1 text-sm font-semibold">
        <span>{t('examenes.buscarPregunta')}</span>
        <Entrada type="search" value={texto} placeholder={t('examenes.buscarPreguntaAyuda')} onChange={(e) => setTexto(e.target.value)} />
      </label>
      {buscable && !resultados.isPending && opciones.length === 0 && (
        <p className="text-sm text-texto-suave">{t('examenes.sinCoincidencias')}</p>
      )}
      {opciones.length > 0 && (
        <div className="flex flex-wrap items-end gap-2">
          <select
            id={idLista}
            aria-label={t('examenes.resultadosBusqueda')}
            size={Math.min(8, Math.max(2, opciones.length))}
            value={actual}
            onChange={(e) => setElegida(e.target.value)}
            onDoubleClick={(e) => confirmar((e.target as HTMLOptionElement).value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault()
                confirmar()
              }
            }}
            className={cn(claseCampo, 'min-w-0 flex-1 py-1')}
          >
            {opciones.map((p) => (
              <option key={p.id} value={p.id} className="whitespace-normal rounded px-1 py-1">
                {`${p.id}. ${p.enunciado}${p.estado === 'BORRADOR' ? ` (${t('examenes.borrador')})` : ''}`}
              </option>
            ))}
          </select>
          <Boton type="button" variante="secundario" tamano="sm" disabled={!actual} onClick={() => confirmar()}>
            <Plus /> {t('examenes.anadirElegida')}
          </Boton>
        </div>
      )}
    </div>
  )
}
