import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, ClipboardList, LogOut, Shuffle, Trophy, Users, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { formatear } from '@/lib/formato'
import { CLAVE_MIS_GRUPOS, CLAVE_MIS_INVITACIONES, useMisGrupos, useMisInvitaciones } from '@/lib/grupos'

const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleDateString('es-ES', { dateStyle: 'medium' }) : '')

/**
 * Invitaciones y grupos del opositor (plan §6): con qué empresas comparte sus resultados y
 * cómo dejar de hacerlo.
 */
export function MisGrupos() {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const invitaciones = useMisInvitaciones()
  const grupos = useMisGrupos()
  const [saliendo, setSaliendo] = useState<number | null>(null)
  const [clasificacion, setClasificacion] = useState<number | null>(null)
  const recargar = () => {
    void cliente.invalidateQueries({ queryKey: CLAVE_MIS_INVITACIONES })
    void cliente.invalidateQueries({ queryKey: CLAVE_MIS_GRUPOS })
  }
  const responder = useMutation({
    mutationFn: async ({ id, aceptar }: { id: number; aceptar: boolean }) => {
      const params = { path: { id } }
      if (aceptar) return void exigir(await api.POST('/api/v1/invitaciones/{id}/aceptar', { params }))
      const r = await api.POST('/api/v1/invitaciones/{id}/rechazar', { params })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: recargar,
  })
  const salir = useMutation({
    mutationFn: async (grupoId: number) => {
      const r = await api.DELETE('/api/v1/mis-grupos/{grupoId}', { params: { path: { grupoId } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      setSaliendo(null)
      recargar()
    },
  })
  const pendientes = invitaciones.data ?? []
  const lista = grupos.data ?? []

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <h1 className="text-3xl font-extrabold">{t('misGrupos.titulo')}</h1>
      <ErrorOperacion error={invitaciones.error ?? grupos.error} />

      {pendientes.length > 0 && (
        <section aria-labelledby="titulo-invitaciones" className="space-y-3">
          <h2 id="titulo-invitaciones" className="text-2xl font-bold">
            {t('misGrupos.invitaciones')}
          </h2>
          <ul className="space-y-3">
            {pendientes.map((i) => (
              <li key={i.id}>
                <Tarjeta className="space-y-3">
                  <p>
                    {t('misGrupos.teInvita', { empresa: i.empresaNombre, grupo: i.grupoTitulo })}{' '}
                    <span className="text-sm text-texto-suave">· {fecha(i.fechaCreacion)}</span>
                  </p>
                  <p className="text-sm text-texto-suave">{t('misGrupos.alAceptar', { empresa: i.empresaNombre })}</p>
                  <div className="flex flex-wrap gap-2">
                    <Boton tamano="sm" disabled={responder.isPending} onClick={() => responder.mutate({ id: i.id!, aceptar: true })}>
                      <Check /> {t('misGrupos.aceptar')}
                    </Boton>
                    <Boton
                      tamano="sm"
                      variante="secundario"
                      disabled={responder.isPending}
                      onClick={() => responder.mutate({ id: i.id!, aceptar: false })}
                    >
                      <X /> {t('misGrupos.rechazar')}
                    </Boton>
                  </div>
                </Tarjeta>
              </li>
            ))}
          </ul>
          <ErrorOperacion error={responder.error} />
        </section>
      )}

      <ExamenesAsignados />

      <section aria-labelledby="titulo-mis-grupos" className="space-y-3">
        <h2 id="titulo-mis-grupos" className="text-2xl font-bold">
          {t('misGrupos.grupos')}
        </h2>
        <p className="text-sm text-texto-suave">{t('misGrupos.privacidad')}</p>
        {grupos.isPending ? (
          <div aria-busy="true" className="h-24 animate-pulse rounded-tarjeta bg-superficie-2" />
        ) : lista.length === 0 ? (
          <Tarjeta className="flex items-center gap-3">
            <Users aria-hidden className="size-6 text-texto-suave" />
            <p>{t('misGrupos.ninguno')}</p>
          </Tarjeta>
        ) : (
          <ul className="space-y-3">
            {lista.map((g) => (
              <li key={g.grupoId} className="space-y-2">
                <Tarjeta className="flex flex-wrap items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="font-bold">{g.titulo}</p>
                    <p className="text-sm text-texto-suave">
                      {g.empresaNombre}
                      {g.oposicionTitulo && <> · {g.oposicionTitulo}</>} · {t('misGrupos.desde', { fecha: fecha(g.desde) })}
                    </p>
                  </div>
                  {(g.favoritas ?? []).length > 0 && (
                    <Boton tamano="sm" variante="secundario" comoHijo>
                      <Link to={`/practicar?grupo=${g.grupoId}`} title={(g.favoritas ?? []).map((c) => c.nombre).join(', ')}>
                        <Shuffle /> {t('misGrupos.practicarFavoritas')}
                      </Link>
                    </Boton>
                  )}
                  {g.ranking && (
                    <Boton
                      tamano="sm"
                      variante="secundario"
                      aria-expanded={clasificacion === g.grupoId}
                      onClick={() => setClasificacion(clasificacion === g.grupoId ? null : g.grupoId!)}
                    >
                      <Trophy /> {t('misGrupos.verRanking')}
                    </Boton>
                  )}
                  {saliendo === g.grupoId ? (
                    <span className="inline-flex flex-wrap items-center gap-2">
                      <Boton tamano="sm" variante="peligro" disabled={salir.isPending} onClick={() => salir.mutate(g.grupoId!)}>
                        {t('misGrupos.confirmarSalir')}
                      </Boton>
                      <Boton tamano="sm" variante="fantasma" onClick={() => setSaliendo(null)}>
                        {t('formulario.cancelar')}
                      </Boton>
                    </span>
                  ) : (
                    <Boton tamano="sm" variante="secundario" onClick={() => setSaliendo(g.grupoId!)}>
                      <LogOut /> {t('misGrupos.salir')}
                    </Boton>
                  )}
                </Tarjeta>
                {clasificacion === g.grupoId && <Ranking grupoId={g.grupoId!} />}
              </li>
            ))}
          </ul>
        )}
        <ErrorOperacion error={salir.error} />
      </section>
    </div>
  )
}

function Ranking({ grupoId }: { grupoId: number }) {
  const { t } = useTranslation()
  const puestos = useQuery({
    queryKey: ['grupos', grupoId, 'ranking'],
    queryFn: async () => exigir(await api.GET('/api/v1/mis-grupos/{grupoId}/ranking', { params: { path: { grupoId } } })),
  })
  if (puestos.error) return <ErrorOperacion error={puestos.error} />
  const lista = puestos.data ?? []
  return (
    <Tarjeta className="overflow-x-auto">
      <p className="mb-2 text-sm text-texto-suave">{t('misGrupos.explicacionRanking')}</p>
      {lista.length === 0 ? (
        <p className="text-sm">{t('misGrupos.rankingVacio')}</p>
      ) : (
        <table className="w-full text-sm">
          <caption className="sr-only">{t('misGrupos.verRanking')}</caption>
          <thead className="text-left text-texto-suave">
            <tr>
              <th className="p-2">#</th>
              <th className="p-2">{t('misGrupos.alumno')}</th>
              <th className="p-2 text-right">{t('misGrupos.aciertos')}</th>
              <th className="p-2 text-right">{t('misGrupos.acierto')}</th>
            </tr>
          </thead>
          <tbody>
            {lista.map((p) => (
              <tr key={p.posicion} className={p.yo ? 'border-t border-borde bg-marca-suave font-semibold' : 'border-t border-borde'}>
                <td className="p-2 tabular-nums">{p.posicion}</td>
                <td className="p-2">
                  {p.nick}
                  {p.yo && <span className="text-texto-suave"> ({t('misGrupos.tu')})</span>}
                </td>
                <td className="p-2 text-right tabular-nums">
                  {formatear(p.aciertos ?? 0)} / {formatear(p.respuestas ?? 0)}
                </td>
                <td className="p-2 text-right tabular-nums">{p.porcentajeAcierto == null ? '—' : `${formatear(p.porcentajeAcierto)} %`}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </Tarjeta>
  )
}

const fechaHora = (iso?: string) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')

/** Exámenes que la empresa ha asignado a mis grupos, con su plazo. */
function ExamenesAsignados() {
  const { t } = useTranslation()
  const examenes = useQuery({
    queryKey: ['mis-grupos', 'examenes'],
    queryFn: async () => exigir(await api.GET('/api/v1/mis-grupos/examenes')),
  })
  const lista = examenes.data ?? []
  if (lista.length === 0) return <ErrorOperacion error={examenes.error} />
  return (
    <section aria-labelledby="titulo-examenes-asignados" className="space-y-3">
      <h2 id="titulo-examenes-asignados" className="text-2xl font-bold">
        {t('misGrupos.examenes')}
      </h2>
      <ul className="space-y-3">
        {lista.map((e) => (
          <li key={e.id}>
            <Tarjeta className="flex flex-wrap items-center justify-between gap-3">
              <div className="min-w-0">
                <p className="font-bold">
                  {e.titulo}{' '}
                  <Etiqueta className={e.plazo === 'ABIERTA' ? 'bg-acierto-suave' : 'bg-superficie-2'}>{t(`grupo.plazos.${e.plazo}`)}</Etiqueta>
                </p>
                <p className="text-sm text-texto-suave">
                  {e.empresaNombre} · {e.grupoTitulo}
                  {e.plazo === 'PROXIMA' && e.apertura && <> · {t('misGrupos.abreEl', { fecha: fechaHora(e.apertura) })}</>}
                  {e.plazo === 'ABIERTA' && e.cierre && <> · {t('misGrupos.cierraEl', { fecha: fechaHora(e.cierre) })}</>}
                  {e.plazo === 'CERRADA' && e.cierre && <> · {t('misGrupos.cerroEl', { fecha: fechaHora(e.cierre) })}</>}
                </p>
              </div>
              {e.plazo === 'ABIERTA' && (
                <Boton tamano="sm" comoHijo>
                  <Link to={`/examenes/plantillas/${e.plantillaId}`}>
                    <ClipboardList /> {t('misGrupos.hacerExamen')}
                  </Link>
                </Boton>
              )}
            </Tarjeta>
          </li>
        ))}
      </ul>
    </section>
  )
}
