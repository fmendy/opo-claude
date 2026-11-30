import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Ban, RotateCcw, Search } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { useSesion } from '@/auth/sesion'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Paginador, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Usuario = components['schemas']['UsuarioAdminDto']
const ESTADOS = ['ACTIVO', 'SUSPENDIDO', 'ANONIMIZADO'] as const
const COLOR_ESTADO: Record<string, string> = { ACTIVO: 'bg-acierto-suave', SUSPENDIDO: 'bg-fallo-suave text-fallo', ANONIMIZADO: 'bg-superficie-2' }
const fecha = (iso?: string | null) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')

/** Usuarios: búsqueda por nick y suspensión o reactivación de cuentas. */
export function AdminUsuarios() {
  const { t } = useTranslation()
  const [borrador, setBorrador] = useState('')
  const [texto, setTexto] = useState('')
  const [estado, setEstado] = useState('')
  const [pagina, setPagina] = useState(0)
  const lista = useQuery({
    queryKey: ['admin', 'usuarios', texto, estado, pagina],
    queryFn: async () =>
      exigir(
        await api.GET('/api/v1/admin/usuarios', {
          params: { query: { texto: texto || undefined, estado: estado || undefined, pagina, tamano: 20 } },
        }),
      ),
  })
  const usuarios = lista.data?.contenido ?? []
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('adminUsuarios.titulo')} />
      <p className="text-sm text-texto-suave">{t('adminUsuarios.explicacion')}</p>
      <form
        role="search"
        className="flex flex-wrap items-end gap-2"
        onSubmit={(e) => {
          e.preventDefault()
          setTexto(borrador.trim())
          setPagina(0)
        }}
      >
        <Campo etiqueta={t('adminUsuarios.buscar')} className="min-w-0 flex-1">
          <Entrada type="search" value={borrador} onChange={(e) => setBorrador(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('adminUsuarios.estado')}>
          <Selector
            value={estado}
            onChange={(e) => {
              setEstado(e.target.value)
              setPagina(0)
            }}
          >
            <option value="">{t('adminUsuarios.todos')}</option>
            {ESTADOS.map((e) => (
              <option key={e} value={e}>
                {t(`adminUsuarios.estados.${e}`)}
              </option>
            ))}
          </Selector>
        </Campo>
        <Boton type="submit" variante="secundario" className="mb-0.5" aria-label={t('adminUsuarios.buscar')}>
          <Search />
        </Boton>
      </form>
      <ErrorOperacion error={lista.error} />
      {lista.isPending ? (
        <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : usuarios.length === 0 ? (
        <Tarjeta>{t('adminUsuarios.vacia')}</Tarjeta>
      ) : (
        <ul className="space-y-3">
          {usuarios.map((u) => (
            <li key={u.id}>
              <FichaUsuario usuario={u} />
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function FichaUsuario({ usuario: u }: { usuario: Usuario }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const yo = useSesion((s) => s.usuario?.id)
  const [motivo, setMotivo] = useState('')
  const suspendido = u.estado === 'SUSPENDIDO'
  const cambiar = useMutation({
    mutationFn: async () => {
      // 204 sin cuerpo: solo hay que comprobar el error
      const r = await api.POST('/api/v1/admin/usuarios/{id}/suspension', {
        params: { path: { id: u.id! } },
        body: { suspendido: !suspendido, version: u.version!, motivo: motivo.trim() || undefined },
      })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      setMotivo('')
      void cliente.invalidateQueries({ queryKey: ['admin', 'usuarios'] })
    },
  })
  const editable = u.estado !== 'ANONIMIZADO' && u.id !== yo && (suspendido || !u.roles?.includes('ADMINISTRADOR'))
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-center gap-2">
        <h2 className="font-bold">@{u.nick}</h2>
        <Etiqueta className={COLOR_ESTADO[u.estado ?? ''] ?? ''}>{t(`adminUsuarios.estados.${u.estado}`)}</Etiqueta>
        {u.roles?.map((r) => (
          <Etiqueta key={r} className="bg-superficie-2">{r}</Etiqueta>
        ))}
      </div>
      <p className="text-sm text-texto-suave">
        {u.ultimoAcceso ? t('adminUsuarios.ultimoAcceso', { fecha: fecha(u.ultimoAcceso) }) : t('adminUsuarios.sinAcceso')}
        {' · '}
        {t('adminUsuarios.alta', { fecha: fecha(u.fechaCreacion) })}
        {u.telegram && <> · {t('adminUsuarios.telegram')}</>}
      </p>
      {editable && (
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            cambiar.mutate()
          }}
        >
          <Campo etiqueta={t('adminUsuarios.motivo')} className="min-w-0 flex-1">
            <Entrada maxLength={400} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
          </Campo>
          <Boton type="submit" variante={suspendido ? 'secundario' : 'peligro'} disabled={cambiar.isPending} className="mb-0.5">
            {suspendido ? <RotateCcw /> : <Ban />} {suspendido ? t('adminUsuarios.reactivar') : t('adminUsuarios.suspender')}
          </Boton>
        </form>
      )}
      <ErrorOperacion error={cambiar.error} />
    </Tarjeta>
  )
}
