import { useQuery } from '@tanstack/react-query'
import { Info, TriangleAlert, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { claveAviso, guardarCerrados, leerCerrados } from '@/lib/avisos'
import { cn } from '@/lib/utils'

/**
 * Avisos generales vigentes de la administración («Mantenimiento del servidor el día X»), encima
 * del contenido de todas las páginas, con o sin sesión. Cada uno se puede cerrar y queda cerrado
 * en este navegador mientras no cambie.
 */
export function AvisosGenerales() {
  const { t } = useTranslation()
  const [cerrados, setCerrados] = useState(leerCerrados)
  const avisos = useQuery({
    queryKey: ['avisos'],
    queryFn: async () => exigir(await api.GET('/api/v1/avisos')),
    staleTime: 5 * 60_000,
  })
  // El aviso es accesorio: ante una respuesta inesperada no se pinta nada
  const vigentes = Array.isArray(avisos.data) ? avisos.data : []
  const visibles = vigentes.filter((a) => !cerrados.includes(claveAviso(a)))
  if (visibles.length === 0) return null
  return (
    <section aria-label={t('avisos.region')} className="mb-6 space-y-2">
      {visibles.map((a) => {
        const Icono = a.importante ? TriangleAlert : Info
        return (
          <div
            key={a.id}
            className={cn(
              'flex items-start gap-3 rounded-tarjeta border p-3 text-sm',
              a.importante ? 'border-fallo/40 bg-fallo-suave' : 'border-marca/30 bg-marca-suave',
            )}
          >
            <Icono aria-hidden className={cn('mt-0.5 size-5 shrink-0', a.importante ? 'text-fallo' : 'text-marca')} />
            <p className="min-w-0 flex-1 whitespace-pre-line">
              {a.importante && <span className="sr-only">{t('avisos.importante')}: </span>}
              {a.texto}
            </p>
            <button
              type="button"
              aria-label={t('avisos.cerrar')}
              className="-m-1 rounded-full p-1 text-texto-suave hover:bg-superficie-2 hover:text-texto"
              onClick={() => {
                const nuevos = [...cerrados, claveAviso(a)]
                setCerrados(nuevos)
                guardarCerrados(nuevos, vigentes.map(claveAviso))
              }}
            >
              <X className="size-4" />
            </button>
          </div>
        )
      })}
    </section>
  )
}
