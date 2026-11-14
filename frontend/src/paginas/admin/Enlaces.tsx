import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { BotonEliminar, Campo, Casilla, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Enlace = components['schemas']['EnlaceInteresDto']
type Categoria = components['schemas']['CategoriaEnlaceDto']

/** Enlaces de interés del pie de página y sus categorías. */
export function AdminEnlaces() {
  const { t } = useTranslation()
  const categorias = useQuery({
    queryKey: ['admin', 'enlaces', 'categorias'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/enlaces/categorias')),
  })
  const enlaces = useQuery({
    queryKey: ['admin', 'enlaces', 'lista'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/enlaces')),
  })
  const [nuevo, setNuevo] = useState(false)
  const lista = categorias.data ?? []
  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <CabeceraAdmin titulo={t('adminEnlaces.titulo')} />
      <p className="text-texto-suave">{t('adminEnlaces.explicacion')}</p>
      <ErrorOperacion error={categorias.error ?? enlaces.error} />

      <section aria-labelledby="cat-enlaces" className="space-y-3">
        <h2 id="cat-enlaces" className="text-xl font-bold">
          {t('adminEnlaces.categorias')}
        </h2>
        <ul className="space-y-2">
          {lista.map((c) => (
            <li key={c.id}>
              <FormularioCategoria categoria={c} />
            </li>
          ))}
          <li>
            <FormularioCategoria />
          </li>
        </ul>
      </section>

      <section aria-labelledby="lista-enlaces" className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 id="lista-enlaces" className="text-xl font-bold">
            {t('adminEnlaces.enlaces')}
          </h2>
          {!nuevo && lista.length > 0 && (
            <Boton tamano="sm" onClick={() => setNuevo(true)}>
              <Plus /> {t('adminEnlaces.nuevo')}
            </Boton>
          )}
        </div>
        {nuevo && <FormularioEnlace categorias={lista} cerrar={() => setNuevo(false)} />}
        {lista.map((c) => {
          const deCategoria = (enlaces.data ?? []).filter((e) => e.categoriaId === c.id)
          if (deCategoria.length === 0) return null
          return (
            <div key={c.id} className="space-y-2">
              <h3 className="font-semibold text-texto-suave">{c.nombre}</h3>
              <ul className="space-y-2">
                {deCategoria.map((e) => (
                  <li key={e.id}>
                    <FichaEnlace enlace={e} categorias={lista} />
                  </li>
                ))}
              </ul>
            </div>
          )
        })}
      </section>
    </div>
  )
}

function useRefrescar() {
  const cliente = useQueryClient()
  return () => {
    void cliente.invalidateQueries({ queryKey: ['admin', 'enlaces'] })
    void cliente.invalidateQueries({ queryKey: ['enlaces-interes'] })
  }
}

function FormularioCategoria({ categoria }: { categoria?: Categoria }) {
  const { t } = useTranslation()
  const refrescar = useRefrescar()
  const [nombre, setNombre] = useState(categoria?.nombre ?? '')
  const [orden, setOrden] = useState(String(categoria?.orden ?? 0))
  const guardar = useMutation({
    mutationFn: async () => {
      const body = { nombre, orden: Number(orden) || 0, version: categoria?.version }
      return categoria
        ? exigir(await api.PUT('/api/v1/admin/enlaces/categorias/{id}', { params: { path: { id: categoria.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/enlaces/categorias', { body }))
    },
    onSuccess: () => {
      if (!categoria) {
        setNombre('')
        setOrden('0')
      }
      refrescar()
    },
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/enlaces/categorias/{id}', { params: { path: { id: categoria!.id! }, query: { version: categoria!.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: refrescar,
  })
  return (
    <Tarjeta className="space-y-2 p-3 sm:p-3">
      <form
        className="flex flex-wrap items-end gap-2"
        onSubmit={(e) => {
          e.preventDefault()
          guardar.mutate()
        }}
      >
        <Campo etiqueta={categoria ? t('adminEnlaces.nombreCategoria') : t('adminEnlaces.nuevaCategoria')} className="min-w-40 flex-1">
          <Entrada required maxLength={100} value={nombre} onChange={(e) => setNombre(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('admin.orden')} className="w-20">
          <Entrada type="number" min={0} value={orden} onChange={(e) => setOrden(e.target.value)} />
        </Campo>
        <Boton type="submit" tamano="sm" variante="secundario" className="mb-1" disabled={guardar.isPending || !nombre.trim()}>
          {categoria ? t('formulario.guardar') : <><Plus /> {t('admin.crear')}</>}
        </Boton>
        {categoria && (
          <span className="mb-1 flex items-center gap-2">
            <span className="text-xs text-texto-suave">{t('adminEnlaces.enlacesN', { count: categoria.enlaces })}</span>
            <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />
          </span>
        )}
      </form>
      <ErrorOperacion error={guardar.error ?? eliminar.error} />
    </Tarjeta>
  )
}

function FichaEnlace({ enlace: e, categorias }: { enlace: Enlace; categorias: Categoria[] }) {
  const { t } = useTranslation()
  const refrescar = useRefrescar()
  const [editando, setEditando] = useState(false)
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/enlaces/{id}', { params: { path: { id: e.id! }, query: { version: e.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: refrescar,
  })
  if (editando) return <FormularioEnlace enlace={e} categorias={categorias} cerrar={() => setEditando(false)} />
  return (
    <Tarjeta className="flex flex-wrap items-start justify-between gap-2 p-3 sm:p-3">
      <div className="min-w-0 space-y-0.5">
        <p className="font-semibold">
          {e.titulo} {!e.activo && <Etiqueta>{t('adminEnlaces.oculto')}</Etiqueta>}
        </p>
        <a href={e.url} target="_blank" rel="noopener noreferrer" className="block truncate text-sm text-marca underline">
          {e.url}
        </a>
        {e.descripcion && <p className="text-sm text-texto-suave">{e.descripcion}</p>}
      </div>
      <div className="flex items-center gap-1">
        <Boton tamano="sm" variante="fantasma" onClick={() => setEditando(true)}>
          <Pencil /> {t('formulario.editar')}
        </Boton>
        <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />
      </div>
      <ErrorOperacion error={eliminar.error} />
    </Tarjeta>
  )
}

function FormularioEnlace({ enlace, categorias, cerrar }: { enlace?: Enlace; categorias: Categoria[]; cerrar: () => void }) {
  const { t } = useTranslation()
  const refrescar = useRefrescar()
  const [categoriaId, setCategoriaId] = useState(enlace?.categoriaId ?? categorias[0]?.id ?? 0)
  const [titulo, setTitulo] = useState(enlace?.titulo ?? '')
  const [url, setUrl] = useState(enlace?.url ?? 'https://')
  const [descripcion, setDescripcion] = useState(enlace?.descripcion ?? '')
  const [orden, setOrden] = useState(String(enlace?.orden ?? 0))
  const [activo, setActivo] = useState(enlace?.activo ?? true)
  const guardar = useMutation({
    mutationFn: async () => {
      const body = { categoriaId, titulo, url, descripcion: descripcion.trim() || undefined, orden: Number(orden) || 0, activo, version: enlace?.version }
      return enlace
        ? exigir(await api.PUT('/api/v1/admin/enlaces/{id}', { params: { path: { id: enlace.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/enlaces', { body }))
    },
    onSuccess: () => {
      refrescar()
      cerrar()
    },
  })
  return (
    <Tarjeta>
      <form
        className="space-y-3"
        onSubmit={(ev) => {
          ev.preventDefault()
          guardar.mutate()
        }}
      >
        <div className="grid gap-3 sm:grid-cols-2">
          <Campo etiqueta={t('adminEnlaces.texto')}>
            <Entrada required maxLength={200} value={titulo} onChange={(ev) => setTitulo(ev.target.value)} />
          </Campo>
          <Campo etiqueta={t('adminEnlaces.categoria')}>
            <Selector value={categoriaId} onChange={(ev) => setCategoriaId(Number(ev.target.value))}>
              {categorias.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.nombre}
                </option>
              ))}
            </Selector>
          </Campo>
        </div>
        <Campo etiqueta={t('adminEnlaces.url')} ayuda={t('adminEnlaces.urlAyuda')}>
          <Entrada type="url" required maxLength={500} pattern="https?://.+" value={url} onChange={(ev) => setUrl(ev.target.value)} />
        </Campo>
        <Campo etiqueta={t('adminEnlaces.descripcion')} ayuda={t('adminEnlaces.descripcionAyuda')}>
          <Entrada maxLength={500} value={descripcion} onChange={(ev) => setDescripcion(ev.target.value)} />
        </Campo>
        <div className="flex flex-wrap items-end gap-4">
          <Campo etiqueta={t('admin.orden')} className="w-24">
            <Entrada type="number" min={0} value={orden} onChange={(ev) => setOrden(ev.target.value)} />
          </Campo>
          <span className="mb-2">
            <Casilla etiqueta={t('adminEnlaces.visible')} checked={activo} onChange={(ev) => setActivo(ev.target.checked)} />
          </span>
        </div>
        <ErrorOperacion error={guardar.error} />
        <div className="flex gap-2">
          <Boton type="submit" disabled={guardar.isPending}>
            {t('formulario.guardar')}
          </Boton>
          <Boton type="button" variante="fantasma" onClick={cerrar}>
            {t('formulario.cancelar')}
          </Boton>
        </div>
      </form>
    </Tarjeta>
  )
}
