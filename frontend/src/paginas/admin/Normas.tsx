import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ExternalLink, Pencil, Plus, Save, Search } from 'lucide-react'
import { type FormEvent, useDeferredValue, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { BotonEliminar, Campo, Casilla, Entrada, ErrorOperacion, Paginador } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Norma = components['schemas']['NormaDto']

/** Normas que se citan como fundamento de las preguntas. */
export function AdminNormas() {
  const { t } = useTranslation()
  const [texto, setTexto] = useState('')
  const [pagina, setPagina] = useState(0)
  const [editando, setEditando] = useState<number | 'nueva' | null>(null)
  const busqueda = useDeferredValue(texto.trim())
  const lista = useQuery({
    queryKey: ['admin-normas', busqueda, pagina],
    placeholderData: (anterior) => anterior,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/normas', { params: { query: { texto: busqueda || undefined, pagina, tamano: 20 } } })),
  })

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('admin.normas')}>
        {editando !== 'nueva' && (
          <Boton tamano="sm" onClick={() => setEditando('nueva')}>
            <Plus /> {t('admin.nuevaNorma')}
          </Boton>
        )}
      </CabeceraAdmin>
      {editando === 'nueva' && <FormularioNorma cerrar={() => setEditando(null)} />}
      <label className="relative block">
        <Search aria-hidden className="absolute left-3 top-2.5 size-5 text-texto-suave" />
        <Entrada
          className="pl-10"
          value={texto}
          placeholder={t('admin.buscarNorma')}
          aria-label={t('admin.buscarNorma')}
          onChange={(e) => {
            setTexto(e.target.value)
            setPagina(0)
          }}
        />
      </label>
      <Tarjeta className="p-0 sm:p-0">
        <ul className="divide-y divide-borde">
          {lista.data?.contenido?.map((n) =>
            editando === n.id ? (
              <li key={n.id} className="p-3">
                <FormularioNorma norma={n} cerrar={() => setEditando(null)} />
              </li>
            ) : (
              <li key={n.id} className="flex items-start gap-3 p-4">
                <div className="flex-1">
                  <p className="font-semibold">{n.titulo}</p>
                  <p className="flex flex-wrap items-center gap-2 text-xs text-texto-suave">
                    {n.identificadorBoe}
                    {!n.vigente && <Etiqueta className="bg-fallo-suave">{t('admin.noVigente')}</Etiqueta>}
                    {n.fechaUltimaModificacion && (
                      <span>{t('admin.modificadaEl', { fecha: new Date(`${n.fechaUltimaModificacion}T12:00:00`).toLocaleDateString('es-ES') })}</span>
                    )}
                    {n.url && (
                      <a href={n.url} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-1 text-marca underline">
                        {t('admin.textoConsolidado')} <ExternalLink className="size-3" />
                      </a>
                    )}
                  </p>
                </div>
                <MarcarModificada normaId={n.id!} titulo={n.titulo!} />
                <button
                  type="button"
                  onClick={() => setEditando(n.id!)}
                  aria-label={t('admin.editarNombre', { nombre: n.titulo })}
                  className="rounded-lg p-1.5 text-texto-suave hover:bg-superficie-2"
                >
                  <Pencil className="size-4" />
                </button>
              </li>
            ),
          )}
        </ul>
      </Tarjeta>
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function FormularioNorma({ norma, cerrar }: { norma?: Norma; cerrar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [titulo, setTitulo] = useState(norma?.titulo ?? '')
  const [boe, setBoe] = useState(norma?.identificadorBoe ?? '')
  const [url, setUrl] = useState(norma?.url ?? '')
  const [vigente, setVigente] = useState(norma?.vigente ?? true)
  const [revision, setRevision] = useState(norma?.fechaUltimaRevision ?? '')
  const refrescar = () => {
    void cliente.invalidateQueries({ queryKey: ['admin-normas'] })
    void cliente.invalidateQueries({ queryKey: ['normas'] })
    cerrar()
  }
  const guardar = useMutation({
    mutationFn: async () => {
      const body = {
        titulo: titulo.trim(),
        identificadorBoe: boe.trim() || undefined,
        // Con el identificador basta: el enlace al texto consolidado se puede deducir
        url: url.trim() || (boe.trim() ? `https://www.boe.es/buscar/act.php?id=${boe.trim()}` : undefined),
        vigente,
        fechaUltimaRevision: revision || undefined,
        version: norma?.version,
      }
      return norma
        ? exigir(await api.PUT('/api/v1/admin/normas/{id}', { params: { path: { id: norma.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/normas', { body }))
    },
    onSuccess: refrescar,
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/normas/{id}', { params: { path: { id: norma!.id! }, query: { version: norma!.version } } })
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
        <Campo etiqueta={t('admin.titulo')}>
          <Entrada required maxLength={400} value={titulo} onChange={(e) => setTitulo(e.target.value)} />
        </Campo>
        <div className="grid gap-4 sm:grid-cols-2">
          <Campo etiqueta={t('admin.identificadorBoe')} ayuda={t('admin.ayudaIdentificadorBoe')}>
            <Entrada maxLength={40} placeholder="BOE-A-1978-31229" value={boe} onChange={(e) => setBoe(e.target.value.toUpperCase())} />
          </Campo>
          <Campo etiqueta={t('admin.fechaRevision')}>
            <Entrada type="date" value={revision} onChange={(e) => setRevision(e.target.value)} />
          </Campo>
        </div>
        <Campo etiqueta={t('admin.enlaceTexto')} ayuda={t('admin.ayudaEnlaceNorma')}>
          <Entrada type="url" maxLength={500} value={url} onChange={(e) => setUrl(e.target.value)} />
        </Campo>
        <Casilla etiqueta={t('admin.vigente')} checked={vigente} onChange={(e) => setVigente(e.target.checked)} />
        <ErrorOperacion error={guardar.error ?? eliminar.error} />
        <div className="flex flex-wrap items-center gap-2">
          <Boton type="submit" disabled={guardar.isPending || !titulo.trim()}>
            <Save /> {norma ? t('formulario.guardar') : t('admin.crear')}
          </Boton>
          <Boton type="button" variante="fantasma" onClick={cerrar}>
            {t('formulario.cancelar')}
          </Boton>
          {norma && <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />}
        </div>
      </form>
    </Tarjeta>
  )
}

/**
 * Registra que la norma ha cambiado: las preguntas que la citan pasan a revisión de
 * vigencia. Pide confirmación en el propio botón.
 */
function MarcarModificada({ normaId, titulo }: { normaId: number; titulo: string }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [confirmar, setConfirmar] = useState(false)
  const marcar = useMutation({
    mutationFn: async () =>
      exigir(await api.POST('/api/v1/admin/normas/{id}/modificada', { params: { path: { id: normaId } } })),
    onSuccess: () => {
      setConfirmar(false)
      void cliente.invalidateQueries({ queryKey: ['admin-normas'] })
      void cliente.invalidateQueries({ queryKey: ['admin-preguntas'] })
    },
  })
  return (
    <div className="flex flex-col items-end gap-1 text-xs">
      {confirmar ? (
        <span className="flex gap-1">
          <Boton tamano="sm" variante="acento" onClick={() => marcar.mutate()} disabled={marcar.isPending}>
            {t('admin.confirmarModificada')}
          </Boton>
          <Boton tamano="sm" variante="fantasma" onClick={() => setConfirmar(false)}>
            {t('formulario.cancelar')}
          </Boton>
        </span>
      ) : (
        <Boton tamano="sm" variante="secundario" onClick={() => setConfirmar(true)} aria-label={t('admin.marcarModificadaDe', { nombre: titulo })}>
          {t('admin.marcarModificada')}
        </Boton>
      )}
      {marcar.data && <span role="status">{t('admin.preguntasARevisar', { count: marcar.data.afectadas })}</span>}
      {marcar.error && <span role="alert" className="text-fallo">{marcar.error.message}</span>}
    </div>
  )
}
