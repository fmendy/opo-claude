import { useQuery } from '@tanstack/react-query'
import { ArrowRight } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Paginador, ErrorOperacion } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { formatearNota } from '@/lib/examenes'
import { cn } from '@/lib/utils'

/** Intentos del usuario, del más reciente al más antiguo; con {@code limite}, solo los primeros. */
export function MisIntentos({ limite, soloEnCurso }: { limite?: number; soloEnCurso?: boolean }) {
  const { t } = useTranslation()
  const [pagina, setPagina] = useState(0)
  const intentos = useQuery({
    queryKey: ['intentos', soloEnCurso ? 'EN_CURSO' : 'todos', pagina, limite],
    queryFn: async () =>
      exigir(
        await api.GET('/api/v1/intentos', {
          params: { query: { pagina, tamano: limite ?? 20, estado: soloEnCurso ? 'EN_CURSO' : undefined } },
        }),
      ),
  })
  if (intentos.isError) return <ErrorOperacion error={intentos.error} />
  if (intentos.isPending) return <div aria-busy="true" className="h-24 animate-pulse rounded-tarjeta bg-superficie-2" />
  const lista = intentos.data.contenido ?? []
  if (lista.length === 0) {
    return soloEnCurso ? null : <Tarjeta className="text-texto-suave">{t('examenes.sinIntentos')}</Tarjeta>
  }
  return (
    <div className="space-y-3">
      <ul className="space-y-2">
        {lista.map((i) => (
          <li key={i.id}>
            <Link
              to={`/examenes/intentos/${i.id}`}
              className="flex flex-wrap items-center gap-x-4 gap-y-1 rounded-tarjeta border border-borde bg-superficie px-4 py-3 transition-colors hover:border-marca/50"
            >
              <div className="min-w-0 flex-1">
                <p className="truncate font-semibold">{i.titulo}</p>
                <p className="text-xs text-texto-suave">
                  {[i.oposicionTitulo, i.fechaInicio && new Date(i.fechaInicio).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' })]
                    .filter(Boolean)
                    .join(' · ')}
                </p>
              </div>
              <Etiqueta className={cn(i.estado === 'EN_CURSO' && 'bg-acento/25', i.estado === 'ABANDONADO' && 'bg-superficie-2')}>
                {t(`examenes.estado_${i.estado}`)}
              </Etiqueta>
              <span className="text-sm font-semibold">
                {i.estado === 'FINALIZADO'
                  ? `${formatearNota(i.nota)} / ${formatearNota(i.notaMaxima)}`
                  : t('examenes.respondidas', { n: i.respondidas ?? 0, total: i.total ?? 0 })}
              </span>
              <ArrowRight aria-hidden className="size-4 text-texto-suave" />
            </Link>
          </li>
        ))}
      </ul>
      {!limite && <Paginador pagina={pagina} totalPaginas={intentos.data.totalPaginas ?? 0} cambiar={setPagina} />}
    </div>
  )
}
