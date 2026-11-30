import { Shuffle } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import type { components } from '@/api/esquema'
import { formatear } from '@/lib/formato'
import { MINIMO_FIABLE, ordenarPorDebilidad } from './debilidad'

type Grupo = components['schemas']['Grupo']

function enlacePractica(g: Grupo, dimension: 'categorias' | 'temas' | 'oposiciones'): string {
  if (dimension === 'categorias') return `/practicar?categoriaId=${g.id}`
  if (dimension === 'temas') return `/practicar?oposicionId=${g.oposicionId}&temaId=${g.id}`
  return `/practicar?oposicionId=${g.id}`
}

/**
 * Mapa de fortalezas y debilidades: una barra de porcentaje de acierto por grupo, de peor a
 * mejor, con una marca vertical en la media de todos los usuarios. Las cifras van siempre
 * en texto junto a la barra (no se depende del color).
 */
export function ListaGrupos({ grupos, dimension }: { grupos: Grupo[]; dimension: 'categorias' | 'temas' | 'oposiciones' }) {
  const { t } = useTranslation()
  if (grupos.length === 0) return <p className="text-sm text-texto-suave">{t('estadisticas.sinGrupos')}</p>
  const { fiables, pocas } = ordenarPorDebilidad(grupos)
  const hayMedia = grupos.some((g) => g.media)

  return (
    <div className="space-y-4">
      {hayMedia && (
        <p className="flex items-center gap-2 text-xs text-texto-suave">
          <span aria-hidden className="inline-block h-3 w-0.5 bg-texto" /> {t('estadisticas.leyendaMedia')}
        </p>
      )}
      <ul className="space-y-3">
        {fiables.map((g) => (
          <Fila key={g.id} grupo={g} enlace={enlacePractica(g, dimension)} />
        ))}
      </ul>
      {pocas.length > 0 && (
        <div className="space-y-2">
          <p className="text-sm font-semibold text-texto-suave">
            {t('estadisticas.pocasRespuestas', { minimo: MINIMO_FIABLE })}
          </p>
          <ul className="space-y-3 opacity-80">
            {pocas.map((g) => (
              <Fila key={g.id} grupo={g} enlace={enlacePractica(g, dimension)} />
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}

function Fila({ grupo, enlace }: { grupo: Grupo; enlace: string }) {
  const { t } = useTranslation()
  const c = grupo.cifras!
  const pct = c.porcentajeAcierto ?? 0
  const media = grupo.media?.porcentajeAcierto
  return (
    <li className="space-y-1">
      <div className="flex items-baseline justify-between gap-3 text-sm">
        <span className="min-w-0 truncate font-semibold" title={grupo.nombre}>
          {grupo.nombre}
        </span>
        <span className="shrink-0 tabular-nums text-texto-suave">
          <strong className="text-texto">{formatear(pct)} %</strong> · {t('estadisticas.nRespuestas', { count: c.respuestas })}
          {media != null && <> · {t('estadisticas.mediaCorta', { valor: formatear(media) })}</>}
          {c.tiempoMedioMs != null && <> · {t('estadisticas.tiempoCorto', { segundos: formatear(c.tiempoMedioMs / 1000) })}</>}
        </span>
      </div>
      <div className="flex items-center gap-3">
        <div className="relative h-2.5 flex-1 rounded-full bg-superficie-2">
          <div className="h-full rounded-full bg-marca" style={{ width: `${pct}%` }} />
          {media != null && (
            <span aria-hidden className="absolute -top-1 h-4.5 w-0.5 bg-texto" style={{ left: `calc(${media}% - 1px)` }} />
          )}
        </div>
        <Link
          to={enlace}
          aria-label={t('estadisticas.practicarGrupo', { nombre: grupo.nombre })}
          className="rounded-lg p-1.5 text-marca hover:bg-marca-suave"
        >
          <Shuffle aria-hidden className="size-4" />
        </Link>
      </div>
    </li>
  )
}
