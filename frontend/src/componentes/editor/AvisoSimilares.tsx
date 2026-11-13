import { useQuery } from '@tanstack/react-query'
import { Copy } from 'lucide-react'
import { useDeferredValue, useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'

const MINIMO_CARACTERES = 20
const ESPERA_MS = 800

/**
 * Mientras se escribe una pregunta, avisa de las que ya existen iguales o parecidas
 * (plan §7.5). Solo avisa: guardar sigue siendo posible.
 */
export function AvisoSimilares({
  enunciado,
  opciones,
  excluirId,
  base,
}: {
  enunciado: string
  opciones: string[]
  excluirId?: number
  /** Ruta del editor para enlazar las parecidas (solo en administración). */
  base: string
}) {
  const { t } = useTranslation()
  // Espera a que el usuario deje de escribir
  const [consulta, setConsulta] = useState({ enunciado: '', opciones: [] as string[] })
  const diferida = useDeferredValue(consulta)
  useEffect(() => {
    const temporizador = setTimeout(() => setConsulta({ enunciado: enunciado.trim(), opciones: opciones.map((o) => o.trim()).filter(Boolean) }), ESPERA_MS)
    return () => clearTimeout(temporizador)
  }, [enunciado, opciones])

  const similares = useQuery({
    queryKey: ['similares', diferida, excluirId],
    enabled: diferida.enunciado.length >= MINIMO_CARACTERES,
    staleTime: 30_000,
    queryFn: async () =>
      exigir(await api.POST('/api/v1/preguntas/similares', { body: { enunciado: diferida.enunciado, opciones: diferida.opciones, excluirId } })),
  })
  const lista = similares.data ?? []
  if (lista.length === 0) return null
  return (
    <div role="status" className="space-y-2 rounded-xl border border-acento bg-acento/10 p-3 text-sm">
      <p className="flex items-center gap-2 font-semibold">
        <Copy aria-hidden className="size-4 text-acento" /> {t('editor.similaresTitulo', { count: lista.length })}
      </p>
      <ul className="space-y-1">
        {lista.map((s) => (
          <li key={s.preguntaId}>
            <span className="font-semibold">{s.identica ? t('editor.identica') : t('editor.parecida', { parecido: s.parecido })}</span>{' '}
            {base === '/admin/preguntas' ? (
              <Link to={`${base}/${s.preguntaId}`} className="text-marca underline">
                {s.enunciado}
              </Link>
            ) : (
              <span>{s.enunciado}</span>
            )}
          </li>
        ))}
      </ul>
    </div>
  )
}
