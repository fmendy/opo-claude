import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus, Save } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { SelectorTemas, type TemaElegido } from '@/componentes/editor/SelectorTemas'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, BotonEliminar, Campo, Entrada, ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Categoria = components['schemas']['CategoriaDto']

/** Categorías globales: lista, alta, edición (con sus temas) y borrado. */
export function AdminCategorias() {
  const { t } = useTranslation()
  const [editando, setEditando] = useState<number | 'nueva' | null>(null)
  const lista = useQuery({ queryKey: ['categorias'], queryFn: async () => exigir(await api.GET('/api/v1/categorias')) })

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('admin.categorias')}>
        {editando !== 'nueva' && (
          <Boton tamano="sm" onClick={() => setEditando('nueva')}>
            <Plus /> {t('admin.nuevaCategoria')}
          </Boton>
        )}
      </CabeceraAdmin>
      {editando === 'nueva' && <FormularioCategoria cerrar={() => setEditando(null)} />}
      <Tarjeta className="p-0 sm:p-0">
        <ul className="divide-y divide-borde">
          {lista.data?.map((c) =>
            editando === c.id ? (
              <li key={c.id} className="p-3">
                <FormularioCategoria categoria={c} cerrar={() => setEditando(null)} />
              </li>
            ) : (
              <li key={c.id} className="flex items-start gap-3 p-4">
                <div className="flex-1">
                  <p className="font-semibold">{c.nombre}</p>
                  {c.descripcion && <p className="text-sm text-texto-suave">{c.descripcion}</p>}
                  <p className="text-xs text-texto-suave">{t('admin.temasCount', { count: c.temaIds?.length ?? 0 })}</p>
                </div>
                <button
                  type="button"
                  onClick={() => setEditando(c.id!)}
                  aria-label={t('admin.editarNombre', { nombre: c.nombre })}
                  className="rounded-lg p-1.5 text-texto-suave hover:bg-superficie-2"
                >
                  <Pencil className="size-4" />
                </button>
              </li>
            ),
          )}
        </ul>
      </Tarjeta>
    </div>
  )
}

function FormularioCategoria({ categoria, cerrar }: { categoria?: Categoria; cerrar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [nombre, setNombre] = useState(categoria?.nombre ?? '')
  const [descripcion, setDescripcion] = useState(categoria?.descripcion ?? '')
  // Los temas ya asignados solo traen el id: se muestran con su título al cargarlos
  const [temas, setTemas] = useState<TemaElegido[] | null>(categoria ? null : [])
  const asignados = useQuery({
    queryKey: ['categoria-temas', categoria?.id],
    enabled: !!categoria && temas === null,
    queryFn: async () => {
      const opos = exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })).contenido ?? []
      const ids = new Set(categoria!.temaIds ?? [])
      const elegidos: TemaElegido[] = []
      for (const o of opos) {
        const tms = exigir(await api.GET('/api/v1/oposiciones/{id}/temas', { params: { path: { id: o.id! } } }))
        tms.filter((x) => ids.has(x.id!)).forEach((x) => elegidos.push({ id: x.id!, titulo: x.titulo!, oposicion: o.titulo! }))
      }
      return elegidos
    },
  })
  const lista = temas ?? asignados.data ?? []

  const refrescar = () => {
    void cliente.invalidateQueries({ queryKey: ['categorias'] })
    cerrar()
  }
  const guardar = useMutation({
    mutationFn: async () => {
      const body = {
        nombre: nombre.trim(),
        descripcion: descripcion.trim() || undefined,
        // Si no se han llegado a cargar los temas, se conservan los que tenía
        temaIds: temas === null && !asignados.data ? categoria?.temaIds : lista.map((x) => x.id),
        version: categoria?.version,
      }
      return categoria
        ? exigir(await api.PUT('/api/v1/admin/categorias/{id}', { params: { path: { id: categoria.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/categorias', { body }))
    },
    onSuccess: refrescar,
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/categorias/{id}', { params: { path: { id: categoria!.id! }, query: { version: categoria!.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: refrescar,
  })

  function enviar(e: FormEvent) {
    e.preventDefault()
    guardar.mutate()
  }

  return (
    <Tarjeta>
      <form onSubmit={enviar} className="space-y-4">
        <Campo etiqueta={t('admin.nombre')}>
          <Entrada required maxLength={150} value={nombre} onChange={(e) => setNombre(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('admin.descripcion')}>
          <AreaTexto rows={2} maxLength={5000} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
        </Campo>
        <div className="space-y-1 text-sm font-semibold">
          <span>{t('admin.temasCategoria')}</span>
          {categoria && temas === null && asignados.isPending ? (
            <p className="text-xs font-normal text-texto-suave">{t('comun.cargando')}</p>
          ) : (
            <SelectorTemas seleccionados={lista} cambiar={setTemas} maximo={200} />
          )}
        </div>
        <ErrorOperacion error={guardar.error ?? eliminar.error} />
        <div className="flex flex-wrap items-center gap-2">
          <Boton type="submit" disabled={guardar.isPending || !nombre.trim()}>
            <Save /> {categoria ? t('formulario.guardar') : t('admin.crear')}
          </Boton>
          <Boton type="button" variante="fantasma" onClick={cerrar}>
            {t('formulario.cancelar')}
          </Boton>
          {categoria && <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />}
        </div>
      </form>
    </Tarjeta>
  )
}
