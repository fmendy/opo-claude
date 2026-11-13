import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Building2, LogOut, Pencil, UserPlus } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir, refrescarSesion } from '@/api/cliente'
import { tieneRol, useSesion } from '@/auth/sesion'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, BotonEliminar, Campo, Entrada, ErrorOperacion } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { CLAVE_MIS_EMPRESAS, COLOR_ESTADO, type Empresa, type EstadoEmpresa, useMisEmpresas } from '@/lib/empresas'
import { cn } from '@/lib/utils'

const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleDateString('es-ES', { dateStyle: 'medium' }) : '')

/**
 * Empresas del usuario (plan §2): solicitar el alta, ver el estado de la verificación,
 * corregir los datos y, una vez verificada, gestionar los gestores.
 */
export function MiEmpresa() {
  const { t } = useTranslation()
  const mias = useMisEmpresas()
  const usuario = useSesion((s) => s.usuario)
  const [nueva, setNueva] = useState(false)
  const lista = mias.data ?? []
  const verificada = lista.some((e) => e.estado === 'VERIFICADA')
  const rolEnToken = tieneRol(usuario, 'EMPRESA')

  // El rol EMPRESA cambia al verificar o suspender; se renueva el token para que el menú lo refleje
  useEffect(() => {
    if (mias.data && verificada !== rolEnToken) void refrescarSesion()
  }, [mias.data, verificada, rolEnToken])

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <h1 className="text-3xl font-extrabold">{t('empresa.titulo')}</h1>
      <p className="text-texto-suave">{t('empresa.explicacion')}</p>
      {mias.isPending && <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />}
      <ErrorOperacion error={mias.error} />
      {lista.map((e) => (
        <TarjetaEmpresa key={e.id} empresa={e} usuarioId={usuario?.id ?? 0} />
      ))}
      {mias.data &&
        (lista.length === 0 || nueva ? (
          <Tarjeta className="space-y-4">
            <h2 className="text-xl font-bold">{t('empresa.registrar')}</h2>
            <FormularioEmpresa alTerminar={() => setNueva(false)} />
          </Tarjeta>
        ) : (
          <Boton variante="secundario" onClick={() => setNueva(true)}>
            <Building2 /> {t('empresa.registrarOtra')}
          </Boton>
        ))}
    </div>
  )
}

function TarjetaEmpresa({ empresa, usuarioId }: { empresa: Empresa; usuarioId: number }) {
  const { t } = useTranslation()
  const [editando, setEditando] = useState(false)
  const estado = empresa.estado as EstadoEmpresa
  const propietario = empresa.miRol === 'PROPIETARIO'
  return (
    <Tarjeta className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0">
          <h2 className="text-xl font-bold">{empresa.nombre}</h2>
          <p className="text-sm text-texto-suave">
            {t('empresa.nif')}: <span className="font-mono">{empresa.identificadorFiscal}</span> ·{' '}
            {t('empresa.solicitada', { fecha: fecha(empresa.fechaCreacion) })}
          </p>
        </div>
        <Etiqueta className={cn(COLOR_ESTADO[estado])}>{t(`empresa.estados.${estado}`)}</Etiqueta>
      </div>
      <p className="text-sm">{t(`empresa.textoEstado.${estado}`)}</p>
      {empresa.motivoEstado && (
        <p className="rounded-xl bg-fallo-suave p-3 text-sm">
          <span className="font-semibold">{t('empresa.motivo')}:</span> {empresa.motivoEstado}
        </p>
      )}
      {empresa.descripcion && !editando && <p className="whitespace-pre-line text-sm text-texto-suave">{empresa.descripcion}</p>}

      {editando ? (
        <FormularioEmpresa empresa={empresa} alTerminar={() => setEditando(false)} />
      ) : (
        propietario &&
        estado !== 'SUSPENDIDA' && (
          <Boton variante="secundario" tamano="sm" onClick={() => setEditando(true)}>
            <Pencil /> {estado === 'RECHAZADA' ? t('empresa.corregir') : t('empresa.editar')}
          </Boton>
        )
      )}

      <Miembros empresa={empresa} usuarioId={usuarioId} />
    </Tarjeta>
  )
}

function Miembros({ empresa, usuarioId }: { empresa: Empresa; usuarioId: number }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [nick, setNick] = useState('')
  const propietario = empresa.miRol === 'PROPIETARIO'
  const recargar = () => void cliente.invalidateQueries({ queryKey: CLAVE_MIS_EMPRESAS })
  const anadir = useMutation({
    mutationFn: async () =>
      exigir(await api.POST('/api/v1/empresas/{id}/gestores', { params: { path: { id: empresa.id! } }, body: { nick: nick.trim() } })),
    onSuccess: () => {
      setNick('')
      recargar()
    },
  })
  const quitar = useMutation({
    mutationFn: async (miembro: number) => {
      const r = await api.DELETE('/api/v1/empresas/{id}/miembros/{usuarioId}', {
        params: { path: { id: empresa.id!, usuarioId: miembro } },
      })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: recargar,
  })

  return (
    <section aria-labelledby={`miembros-${empresa.id}`} className="space-y-3 border-t border-borde pt-4">
      <h3 id={`miembros-${empresa.id}`} className="font-bold">
        {t('empresa.miembros')}
      </h3>
      <ul className="space-y-2">
        {(empresa.miembros ?? []).map((m) => (
          <li key={m.usuarioId} className="flex flex-wrap items-center justify-between gap-2 text-sm">
            <span>
              <span className="font-semibold">{m.nick}</span>{' '}
              <span className="text-texto-suave">· {t(`empresa.roles.${m.rol}`)}</span>
            </span>
            {m.rol === 'GESTOR' &&
              (m.usuarioId === usuarioId ? (
                <Boton variante="fantasma" tamano="sm" disabled={quitar.isPending} onClick={() => quitar.mutate(m.usuarioId!)}>
                  <LogOut /> {t('empresa.salir')}
                </Boton>
              ) : (
                propietario && <BotonEliminar deshabilitado={quitar.isPending} alEliminar={() => quitar.mutate(m.usuarioId!)} />
              ))}
          </li>
        ))}
      </ul>
      <ErrorOperacion error={quitar.error} />
      {propietario && empresa.estado === 'VERIFICADA' && (
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            anadir.mutate()
          }}
        >
          <Campo etiqueta={t('empresa.nickGestor')} ayuda={t('empresa.ayudaGestor')} className="min-w-0 flex-1">
            <Entrada required maxLength={40} value={nick} onChange={(e) => setNick(e.target.value)} />
          </Campo>
          <Boton type="submit" disabled={anadir.isPending || !nick.trim()} className="mb-5">
            <UserPlus /> {t('empresa.anadirGestor')}
          </Boton>
        </form>
      )}
      <ErrorOperacion error={anadir.error} />
    </section>
  )
}

function FormularioEmpresa({ empresa, alTerminar }: { empresa?: Empresa; alTerminar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [nombre, setNombre] = useState(empresa?.nombre ?? '')
  const [nif, setNif] = useState(empresa?.identificadorFiscal ?? '')
  const [descripcion, setDescripcion] = useState(empresa?.descripcion ?? '')
  const nifFijo = empresa?.estado === 'VERIFICADA' || empresa?.estado === 'SUSPENDIDA'
  const guardar = useMutation({
    mutationFn: async () => {
      const body = { nombre, identificadorFiscal: nif, descripcion: descripcion || undefined, version: empresa?.version }
      return empresa
        ? exigir(await api.PUT('/api/v1/empresas/{id}', { params: { path: { id: empresa.id! } }, body }))
        : exigir(await api.POST('/api/v1/empresas', { body }))
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: CLAVE_MIS_EMPRESAS })
      alTerminar()
    },
  })
  return (
    <form
      className="space-y-4"
      onSubmit={(e) => {
        e.preventDefault()
        guardar.mutate()
      }}
    >
      <Campo etiqueta={t('empresa.nombre')}>
        <Entrada required minLength={2} maxLength={200} value={nombre} onChange={(e) => setNombre(e.target.value)} />
      </Campo>
      <Campo etiqueta={t('empresa.nif')} ayuda={nifFijo ? t('empresa.ayudaNifFijo') : t('empresa.ayudaNif')}>
        <Entrada required maxLength={20} disabled={nifFijo} value={nif} onChange={(e) => setNif(e.target.value)} className="w-48" />
      </Campo>
      <Campo etiqueta={t('empresa.descripcion')} ayuda={t('empresa.ayudaDescripcion')}>
        <AreaTexto rows={3} maxLength={2000} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
      </Campo>
      <div className="flex flex-wrap gap-2">
        <Boton type="submit" disabled={guardar.isPending}>
          {empresa ? t('formulario.guardar') : t('empresa.enviarSolicitud')}
        </Boton>
        {empresa && (
          <Boton type="button" variante="fantasma" onClick={alTerminar}>
            {t('formulario.cancelar')}
          </Boton>
        )}
      </div>
      <ErrorOperacion error={guardar.error} />
    </form>
  )
}
