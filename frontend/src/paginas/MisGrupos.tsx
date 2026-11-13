import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Check, LogOut, Users, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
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
              <li key={g.grupoId}>
                <Tarjeta className="flex flex-wrap items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="font-bold">{g.titulo}</p>
                    <p className="text-sm text-texto-suave">
                      {g.empresaNombre}
                      {g.oposicionTitulo && <> · {g.oposicionTitulo}</>} · {t('misGrupos.desde', { fecha: fecha(g.desde) })}
                    </p>
                  </div>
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
              </li>
            ))}
          </ul>
        )}
        <ErrorOperacion error={salir.error} />
      </section>
    </div>
  )
}
