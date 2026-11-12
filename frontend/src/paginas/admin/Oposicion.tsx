import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus, Save } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, BotonEliminar, Campo, Entrada, ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'
import { CabeceraAdmin } from './CabeceraAdmin'
import { Convocatorias } from './Convocatorias'
import { FormularioOposicion } from './Oposiciones'

type Tema = components['schemas']['TemaDto']
type Pestana = 'datos' | 'temario' | 'convocatorias'

/** Ficha de una oposición: datos, temario base y convocatorias. */
export function AdminOposicion() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const [pestana, setPestana] = useState<Pestana>('datos')
  const oposicion = useQuery({
    queryKey: ['admin-oposicion', id],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/oposiciones/{id}', { params: { path: { id } } })),
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/oposiciones/{id}', { params: { path: { id }, query: { version: oposicion.data?.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['admin-oposiciones'] })
      void navegar('/admin/oposiciones', { replace: true })
    },
  })

  if (!oposicion.data) {
    return oposicion.isError ? (
      <Tarjeta className="mx-auto max-w-3xl text-fallo">{oposicion.error.message}</Tarjeta>
    ) : (
      <div aria-busy="true" className="mx-auto h-80 max-w-3xl animate-pulse rounded-tarjeta bg-superficie-2" />
    )
  }

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={oposicion.data.titulo!} volver="/admin/oposiciones" />
      <div role="tablist" className="flex gap-1 border-b border-borde">
        {(['datos', 'temario', 'convocatorias'] as Pestana[]).map((p) => (
          <button
            key={p}
            type="button"
            role="tab"
            aria-selected={pestana === p}
            onClick={() => setPestana(p)}
            className={cn(
              '-mb-px border-b-2 px-4 py-2 text-sm font-semibold',
              pestana === p ? 'border-marca text-marca' : 'border-transparent text-texto-suave hover:text-texto',
            )}
          >
            {t(`admin.pestanas.${p}`)}
          </button>
        ))}
      </div>

      {pestana === 'datos' && (
        <Tarjeta className="space-y-4">
          <FormularioOposicion
            oposicion={oposicion.data}
            alGuardar={(o) => cliente.setQueryData(['admin-oposicion', id], o)}
          />
          <div className="border-t border-borde pt-4">
            <p className="mb-2 text-sm text-texto-suave">{t('admin.ayudaEliminarOposicion')}</p>
            <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />
            <ErrorOperacion error={eliminar.error} />
          </div>
        </Tarjeta>
      )}
      {pestana === 'temario' && <Temario oposicionId={id} />}
      {pestana === 'convocatorias' && <Convocatorias oposicionId={id} />}
    </div>
  )
}

function Temario({ oposicionId }: { oposicionId: number }) {
  const { t } = useTranslation()
  const [editando, setEditando] = useState<number | 'nuevo' | null>(null)
  const temas = useQuery({
    queryKey: ['admin-temas', oposicionId],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/oposiciones/{id}/temas', { params: { path: { id: oposicionId } } })),
  })
  const lista = temas.data ?? []
  const siguienteOrden = lista.reduce((m, x) => Math.max(m, x.orden ?? 0), 0) + 1

  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-bold">{t('admin.temasCount', { count: lista.length })}</h2>
        {editando !== 'nuevo' && (
          <Boton tamano="sm" variante="secundario" onClick={() => setEditando('nuevo')}>
            <Plus /> {t('admin.nuevoTema')}
          </Boton>
        )}
      </div>
      {editando === 'nuevo' && (
        <FormularioTema oposicionId={oposicionId} orden={siguienteOrden} cerrar={() => setEditando(null)} />
      )}
      <ol className="divide-y divide-borde">
        {lista.map((tm) =>
          editando === tm.id ? (
            <li key={tm.id} className="py-3">
              <FormularioTema oposicionId={oposicionId} tema={tm} cerrar={() => setEditando(null)} />
            </li>
          ) : (
            <li key={tm.id} className="flex items-start gap-3 py-2 text-sm">
              <span className="w-8 shrink-0 text-right tabular-nums text-texto-suave">{tm.orden}.</span>
              <span className="flex-1">{tm.titulo}</span>
              <button
                type="button"
                onClick={() => setEditando(tm.id!)}
                aria-label={t('admin.editarTema', { titulo: tm.titulo })}
                className="rounded-lg p-1.5 text-texto-suave hover:bg-superficie-2"
              >
                <Pencil className="size-4" />
              </button>
            </li>
          ),
        )}
      </ol>
    </Tarjeta>
  )
}

function FormularioTema({ oposicionId, tema, orden, cerrar }: { oposicionId: number; tema?: Tema; orden?: number; cerrar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [titulo, setTitulo] = useState(tema?.titulo ?? '')
  const [descripcion, setDescripcion] = useState(tema?.descripcion ?? '')
  const [posicion, setPosicion] = useState(String(tema?.orden ?? orden ?? 1))
  const refrescar = () => {
    void cliente.invalidateQueries({ queryKey: ['admin-temas', oposicionId] })
    void cliente.invalidateQueries({ queryKey: ['temas', oposicionId] })
    cerrar()
  }
  const guardar = useMutation({
    mutationFn: async () => {
      const body = { oposicionId, titulo: titulo.trim(), descripcion: descripcion.trim() || undefined, orden: Number(posicion) || 0, version: tema?.version }
      return tema
        ? exigir(await api.PUT('/api/v1/admin/temas/{id}', { params: { path: { id: tema.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/temas', { body }))
    },
    onSuccess: refrescar,
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/temas/{id}', { params: { path: { id: tema!.id! }, query: { version: tema!.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: refrescar,
  })

  function enviar(e: FormEvent) {
    e.preventDefault()
    guardar.mutate()
  }

  return (
    <form onSubmit={enviar} className="space-y-3 rounded-xl bg-superficie-2 p-3">
      <div className="grid gap-3 sm:grid-cols-[1fr_6rem]">
        <Campo etiqueta={t('admin.titulo')}>
          <Entrada required maxLength={300} value={titulo} onChange={(e) => setTitulo(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('admin.orden')}>
          <Entrada type="number" min={0} value={posicion} onChange={(e) => setPosicion(e.target.value)} />
        </Campo>
      </div>
      <Campo etiqueta={t('admin.descripcionTema')}>
        <AreaTexto rows={3} maxLength={10000} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
      </Campo>
      <ErrorOperacion error={guardar.error ?? eliminar.error} />
      <div className="flex flex-wrap items-center gap-2">
        <Boton type="submit" tamano="sm" disabled={guardar.isPending || !titulo.trim()}>
          <Save /> {tema ? t('formulario.guardar') : t('admin.crear')}
        </Boton>
        <Boton type="button" tamano="sm" variante="fantasma" onClick={cerrar}>
          {t('formulario.cancelar')}
        </Boton>
        {tema && <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />}
      </div>
    </form>
  )
}
