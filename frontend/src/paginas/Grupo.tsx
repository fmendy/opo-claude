import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Send, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, BotonEliminar, Campo, Casilla, Entrada, ErrorOperacion, Guardado, Selector } from '@/componentes/ui/formulario'
import { ExamenesAsignados, Favoritas } from '@/componentes/empresa/GrupoExamenesFavoritas'
import { ResultadosGrupo } from '@/componentes/empresa/ResultadosGrupo'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { claveGrupo, type Grupo as DatosGrupo } from '@/lib/grupos'
import { cn } from '@/lib/utils'

const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleDateString('es-ES', { dateStyle: 'medium' }) : '')

/** Ficha de un grupo para la empresa: datos, alumnos e invitaciones. */
export function FichaGrupo() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const grupo = useQuery({
    queryKey: claveGrupo(id),
    queryFn: async () => exigir(await api.GET('/api/v1/grupos/{id}', { params: { path: { id } } })),
  })
  const datos = grupo.data

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Link to="/empresa" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft aria-hidden className="size-4" /> {t('grupo.volver')}
      </Link>
      <ErrorOperacion error={grupo.error} />
      {grupo.isPending && <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />}
      {datos && (
        <>
          <h1 className="text-3xl font-extrabold">{datos.titulo}</h1>
          <ResultadosGrupo grupoId={id} />
          <Alumnos grupoId={id} />
          <ExamenesAsignados grupo={datos} />
          <Favoritas key={`fav-${datos.version}`} grupo={datos} />
          <Invitaciones grupo={datos} />
          <DatosDelGrupo key={datos.version} grupo={datos} />
        </>
      )}
    </div>
  )
}

function Alumnos({ grupoId }: { grupoId: number }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const miembros = useQuery({
    queryKey: [...claveGrupo(grupoId), 'miembros'],
    queryFn: async () => exigir(await api.GET('/api/v1/grupos/{id}/miembros', { params: { path: { id: grupoId } } })),
  })
  const expulsar = useMutation({
    mutationFn: async (usuarioId: number) => {
      const r = await api.DELETE('/api/v1/grupos/{id}/miembros/{usuarioId}', { params: { path: { id: grupoId, usuarioId } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => void cliente.invalidateQueries({ queryKey: claveGrupo(grupoId) }),
  })
  const lista = miembros.data ?? []
  return (
    <section aria-labelledby="titulo-alumnos" className="space-y-3">
      <h2 id="titulo-alumnos" className="text-2xl font-bold">
        {t('grupo.alumnos', { count: lista.length })}
      </h2>
      <Tarjeta>
        {lista.length === 0 ? (
          <p className="text-texto-suave">{t('grupo.sinAlumnos')}</p>
        ) : (
          <ul className="divide-y divide-borde">
            {lista.map((m) => (
              <li key={m.usuarioId} className="flex flex-wrap items-center justify-between gap-2 py-2">
                <span>
                  <span className="font-semibold">{m.nick}</span>{' '}
                  <span className="text-sm text-texto-suave">· {t('grupo.desde', { fecha: fecha(m.desde) })}</span>
                </span>
                <BotonEliminar deshabilitado={expulsar.isPending} alEliminar={() => expulsar.mutate(m.usuarioId!)} />
              </li>
            ))}
          </ul>
        )}
        <ErrorOperacion error={expulsar.error ?? miembros.error} />
      </Tarjeta>
    </section>
  )
}

function Invitaciones({ grupo }: { grupo: DatosGrupo }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const id = grupo.id!
  const [nick, setNick] = useState('')
  const lista = useQuery({
    queryKey: [...claveGrupo(id), 'invitaciones'],
    queryFn: async () => exigir(await api.GET('/api/v1/grupos/{id}/invitaciones', { params: { path: { id } } })),
  })
  const recargar = () => void cliente.invalidateQueries({ queryKey: claveGrupo(id) })
  const invitar = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/grupos/{id}/invitaciones', { params: { path: { id } }, body: { nick: nick.trim() } })),
    onSuccess: () => {
      setNick('')
      recargar()
    },
  })
  const cancelar = useMutation({
    mutationFn: async (invitacionId: number) => {
      const r = await api.DELETE('/api/v1/grupos/{id}/invitaciones/{invitacionId}', { params: { path: { id, invitacionId } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: recargar,
  })
  return (
    <section aria-labelledby="titulo-invitaciones" className="space-y-3">
      <h2 id="titulo-invitaciones" className="text-2xl font-bold">
        {t('grupo.invitaciones')}
      </h2>
      <Tarjeta className="space-y-4">
        {grupo.activo ? (
          <form
            className="flex flex-wrap items-end gap-2"
            onSubmit={(e) => {
              e.preventDefault()
              invitar.mutate()
            }}
          >
            <Campo etiqueta={t('grupo.nickInvitado')} ayuda={t('grupo.ayudaInvitar')} className="min-w-0 flex-1">
              <Entrada required maxLength={40} value={nick} onChange={(e) => setNick(e.target.value)} />
            </Campo>
            <Boton type="submit" disabled={invitar.isPending || !nick.trim()} className="mb-5">
              <Send /> {t('grupo.invitar')}
            </Boton>
          </form>
        ) : (
          <p className="text-sm text-texto-suave">{t('grupo.inactivoSinInvitar')}</p>
        )}
        <ErrorOperacion error={invitar.error} />
        {(lista.data ?? []).length > 0 && (
          <ul className="divide-y divide-borde">
            {(lista.data ?? []).map((i) => (
              <li key={i.id} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
                <span>
                  <span className="font-semibold">{i.nick}</span> <span className="text-texto-suave">· {fecha(i.fechaCreacion)}</span>{' '}
                  <Etiqueta className={cn(i.estado === 'ACEPTADA' && 'bg-acierto-suave', i.estado === 'RECHAZADA' && 'bg-fallo-suave')}>
                    {t(`grupo.estadosInvitacion.${i.estado}`)}
                  </Etiqueta>
                </span>
                {i.estado === 'PENDIENTE' && (
                  <Boton tamano="sm" variante="fantasma" disabled={cancelar.isPending} onClick={() => cancelar.mutate(i.id!)}>
                    <X /> {t('grupo.cancelarInvitacion')}
                  </Boton>
                )}
              </li>
            ))}
          </ul>
        )}
        <ErrorOperacion error={cancelar.error ?? lista.error} />
      </Tarjeta>
    </section>
  )
}

function DatosDelGrupo({ grupo }: { grupo: DatosGrupo }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const navegar = useNavigate()
  const id = grupo.id!
  const [titulo, setTitulo] = useState(grupo.titulo ?? '')
  const [oposicionId, setOposicionId] = useState(grupo.oposicionId ? String(grupo.oposicionId) : '')
  const [descripcion, setDescripcion] = useState(grupo.descripcion ?? '')
  const [activo, setActivo] = useState(grupo.activo ?? true)
  const [ranking, setRanking] = useState(grupo.ranking ?? false)
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const guardar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.PUT('/api/v1/grupos/{id}', {
          params: { path: { id } },
          body: { titulo, oposicionId: oposicionId ? Number(oposicionId) : undefined, descripcion: descripcion || undefined, activo, ranking, version: grupo.version },
        }),
      ),
    onSuccess: () => void cliente.invalidateQueries({ queryKey: claveGrupo(id) }),
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/grupos/{id}', { params: { path: { id }, query: { version: grupo.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['empresas'] })
      void navegar('/empresa')
    },
  })
  return (
    <section aria-labelledby="titulo-datos-grupo" className="space-y-3">
      <h2 id="titulo-datos-grupo" className="text-2xl font-bold">
        {t('grupo.datos')}
      </h2>
      <Tarjeta>
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault()
            guardar.mutate()
          }}
        >
          <Campo etiqueta={t('grupo.titulo')}>
            <Entrada required maxLength={200} value={titulo} onChange={(e) => setTitulo(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('grupo.oposicion')}>
            <Selector value={oposicionId} onChange={(e) => setOposicionId(e.target.value)}>
              <option value="">{t('grupo.sinOposicion')}</option>
              {(oposiciones.data?.contenido ?? []).map((o) => (
                <option key={o.id} value={o.id}>
                  {o.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
          <Campo etiqueta={t('grupo.descripcion')}>
            <AreaTexto rows={3} maxLength={2000} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
          </Campo>
          <Casilla etiqueta={t('grupo.activo')} checked={activo} onChange={(e) => setActivo(e.target.checked)} />
          <div>
            <Casilla etiqueta={t('grupo.ranking')} checked={ranking} onChange={(e) => setRanking(e.target.checked)} />
            <p className="ml-6 text-xs text-texto-suave">{t('grupo.ayudaRanking')}</p>
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <span className="flex items-center gap-3">
              <Boton type="submit" disabled={guardar.isPending}>
                {t('formulario.guardar')}
              </Boton>
              <Guardado visible={guardar.isSuccess} />
            </span>
            <BotonEliminar deshabilitado={eliminar.isPending} alEliminar={() => eliminar.mutate()} />
          </div>
          <p className="text-xs text-texto-suave">{t('grupo.ayudaEliminar')}</p>
          <ErrorOperacion error={guardar.error ?? eliminar.error} />
        </form>
      </Tarjeta>
    </section>
  )
}
