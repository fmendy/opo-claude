import { useQuery } from '@tanstack/react-query'
import { Fragment, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { formatear } from '@/lib/formato'

type Cifras = components['schemas']['CifrasGrupo']

const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleDateString('es-ES', { dateStyle: 'medium' }) : '—')
const porcentaje = (c?: Cifras) => (c?.porcentajeAcierto == null ? '—' : `${formatear(c.porcentajeAcierto)} %`)

/**
 * Panel de la empresa para un grupo (plan §7.3): resultados de sus alumnos en las preguntas
 * de la empresa desde que entraron, por alumno y por categoría.
 */
export function ResultadosGrupo({ grupoId }: { grupoId: number }) {
  const { t } = useTranslation()
  const [abierto, setAbierto] = useState<number | null>(null)
  const datos = useQuery({
    queryKey: ['grupos', grupoId, 'estadisticas'],
    queryFn: async () => exigir(await api.GET('/api/v1/grupos/{id}/estadisticas', { params: { path: { id: grupoId } } })),
  })
  const d = datos.data
  return (
    <section aria-labelledby="titulo-resultados" className="space-y-3">
      <h2 id="titulo-resultados" className="text-2xl font-bold">
        {t('resultadosGrupo.titulo')}
      </h2>
      <p className="text-sm text-texto-suave">{t('resultadosGrupo.explicacion')}</p>
      <ErrorOperacion error={datos.error} />
      {datos.isPending && <div aria-busy="true" className="h-32 animate-pulse rounded-tarjeta bg-superficie-2" />}
      {d && (
        <>
          <Tarjeta className="grid grid-cols-3 gap-2 text-center">
            <Dato valor={formatear(d.cifras?.respuestas ?? 0)} texto={t('resultadosGrupo.respuestas')} />
            <Dato valor={porcentaje(d.cifras)} texto={t('resultadosGrupo.acierto')} />
            <Dato valor={formatear(d.alumnos?.length ?? 0)} texto={t('resultadosGrupo.alumnos')} />
          </Tarjeta>
          <Tarjeta className="overflow-x-auto p-0 sm:p-0">
            <table className="w-full text-sm">
              <caption className="sr-only">{t('resultadosGrupo.porAlumno')}</caption>
              <thead className="text-left text-texto-suave">
                <tr>
                  <th className="p-3">{t('resultadosGrupo.alumno')}</th>
                  <th className="p-3 text-right">{t('resultadosGrupo.respuestas')}</th>
                  <th className="p-3 text-right">{t('resultadosGrupo.acierto')}</th>
                  <th className="hidden p-3 sm:table-cell">{t('resultadosGrupo.ultima')}</th>
                </tr>
              </thead>
              <tbody>
                {(d.alumnos ?? []).map((a) => (
                  <Fragment key={a.usuarioId}>
                    <tr className="border-t border-borde">
                      <td className="p-3">
                        <button
                          type="button"
                          aria-expanded={abierto === a.usuarioId}
                          className="font-semibold text-marca underline"
                          onClick={() => setAbierto(abierto === a.usuarioId ? null : a.usuarioId!)}
                        >
                          {a.nick}
                        </button>
                      </td>
                      <td className="p-3 text-right tabular-nums">{formatear(a.cifras?.respuestas ?? 0)}</td>
                      <td className="p-3 text-right tabular-nums">{porcentaje(a.cifras)}</td>
                      <td className="hidden p-3 sm:table-cell">{fecha(a.ultimaRespuesta)}</td>
                    </tr>
                    {abierto === a.usuarioId && (
                      <tr>
                        <td colSpan={4} className="bg-superficie-2 p-3">
                          <DetalleAlumno grupoId={grupoId} usuarioId={a.usuarioId!} />
                        </td>
                      </tr>
                    )}
                  </Fragment>
                ))}
              </tbody>
            </table>
          </Tarjeta>
          {(d.porCategoria ?? []).length > 0 && <TablaCategorias titulo={t('resultadosGrupo.porCategoria')} filas={d.porCategoria ?? []} />}
        </>
      )}
    </section>
  )
}

function Dato({ valor, texto }: { valor: string; texto: string }) {
  return (
    <div>
      <p className="font-titulo text-2xl font-extrabold tabular-nums">{valor}</p>
      <p className="text-xs text-texto-suave">{texto}</p>
    </div>
  )
}

function DetalleAlumno({ grupoId, usuarioId }: { grupoId: number; usuarioId: number }) {
  const { t } = useTranslation()
  const datos = useQuery({
    queryKey: ['grupos', grupoId, 'estadisticas', usuarioId],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/grupos/{id}/miembros/{usuarioId}/estadisticas', { params: { path: { id: grupoId, usuarioId } } })),
  })
  if (datos.error) return <ErrorOperacion error={datos.error} />
  if (!datos.data) return <p aria-busy="true">{t('comun.cargando')}</p>
  const filas = datos.data.porCategoria ?? []
  return filas.length === 0 ? (
    <p className="text-sm text-texto-suave">{t('resultadosGrupo.sinCategorias')}</p>
  ) : (
    <TablaCategorias titulo={t('resultadosGrupo.categoriasDe', { nick: datos.data.nick })} filas={filas} />
  )
}

function TablaCategorias({ titulo, filas }: { titulo: string; filas: components['schemas']['Categoria'][] }) {
  const { t } = useTranslation()
  return (
    <table className="w-full text-sm">
      <caption className="mb-1 text-left font-semibold">{titulo}</caption>
      <thead className="text-left text-texto-suave">
        <tr>
          <th className="p-2">{t('resultadosGrupo.categoria')}</th>
          <th className="p-2 text-right">{t('resultadosGrupo.respuestas')}</th>
          <th className="p-2 text-right">{t('resultadosGrupo.acierto')}</th>
        </tr>
      </thead>
      <tbody>
        {filas.map((c) => (
          <tr key={c.id} className="border-t border-borde">
            <td className="p-2">{c.nombre}</td>
            <td className="p-2 text-right tabular-nums">{formatear(c.cifras?.respuestas ?? 0)}</td>
            <td className="p-2 text-right tabular-nums">{porcentaje(c.cifras)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
