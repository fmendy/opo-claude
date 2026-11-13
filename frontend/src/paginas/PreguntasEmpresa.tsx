import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Plus } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { BotonEliminar, Campo, Entrada, ErrorOperacion, Paginador, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { useMisEmpresas } from '@/lib/empresas'
import { cn } from '@/lib/utils'

/**
 * Preguntas y categorías privadas de una empresa (plan §2): solo las ven su equipo y los
 * alumnos de sus grupos. Publicar o despublicar una pregunta se hace en su ficha.
 */
export function PreguntasEmpresa() {
  const { t } = useTranslation()
  const empresaId = Number(useParams().empresaId)
  const empresa = useMisEmpresas().data?.find((e) => e.id === empresaId)
  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Link to="/empresa" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft aria-hidden className="size-4" /> {t('grupo.volver')}
      </Link>
      <h1 className="text-3xl font-extrabold">{t('preguntasEmpresa.titulo', { empresa: empresa?.nombre ?? '' })}</h1>
      <p className="text-texto-suave">{t('preguntasEmpresa.explicacion')}</p>
      <Preguntas empresaId={empresaId} />
      <Categorias empresaId={empresaId} />
    </div>
  )
}

function Preguntas({ empresaId }: { empresaId: number }) {
  const { t } = useTranslation()
  const [estado, setEstado] = useState('')
  const [pagina, setPagina] = useState(0)
  const lista = useQuery({
    queryKey: ['empresas', empresaId, 'preguntas', estado, pagina],
    queryFn: async () =>
      exigir(
        await api.GET('/api/v1/preguntas/empresa/{empresaId}', {
          params: { path: { empresaId }, query: { estado: estado || undefined, pagina, tamano: 20 } },
        }),
      ),
  })
  const preguntas = lista.data?.contenido ?? []
  return (
    <section aria-labelledby="titulo-preguntas-empresa" className="space-y-3">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h2 id="titulo-preguntas-empresa" className="text-2xl font-bold">
          {t('preguntasEmpresa.preguntas')}
        </h2>
        <Boton comoHijo>
          <Link to={`/mis-preguntas/nueva?empresa=${empresaId}`}>
            <Plus /> {t('preguntasEmpresa.nueva')}
          </Link>
        </Boton>
      </div>
      <Campo etiqueta={t('preguntasEmpresa.filtroEstado')} className="max-w-xs">
        <Selector
          value={estado}
          onChange={(e) => {
            setEstado(e.target.value)
            setPagina(0)
          }}
        >
          <option value="">{t('preguntasEmpresa.todas')}</option>
          <option value="ACTIVA">{t('preguntasEmpresa.publicadas')}</option>
          <option value="BORRADOR">{t('preguntasEmpresa.borradores')}</option>
        </Selector>
      </Campo>
      <ErrorOperacion error={lista.error} />
      {lista.isPending ? (
        <div aria-busy="true" className="h-32 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : preguntas.length === 0 ? (
        <Tarjeta className="text-texto-suave">{t('preguntasEmpresa.sinPreguntas')}</Tarjeta>
      ) : (
        <ul className="space-y-2">
          {preguntas.map((p) => (
            <li key={p.id}>
              <Link
                to={`/mis-preguntas/${p.id}`}
                className="block rounded-tarjeta border border-borde bg-superficie p-4 shadow-tarjeta hover:border-marca/50"
              >
                <Etiqueta className={cn('mb-1', p.estado === 'ACTIVA' ? 'bg-acierto-suave' : 'bg-superficie-2')}>
                  {p.estado === 'ACTIVA' ? t('preguntasEmpresa.publicada') : t(`editor.estados.${p.estado}`, { defaultValue: p.estado })}
                </Etiqueta>
                <Etiqueta className="mb-1 ml-1">
                  {p.visibilidad === 'PUBLICA' ? t('preguntasEmpresa.publica') : t('preguntasEmpresa.soloEmpresa')}
                </Etiqueta>
                <p className="line-clamp-2 font-semibold">{p.enunciado}</p>
              </Link>
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </section>
  )
}

function Categorias({ empresaId }: { empresaId: number }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [nombre, setNombre] = useState('')
  const clave = ['empresas', empresaId, 'categorias']
  const lista = useQuery({
    queryKey: clave,
    queryFn: async () => exigir(await api.GET('/api/v1/empresas/{empresaId}/categorias', { params: { path: { empresaId } } })),
  })
  const recargar = () => {
    void cliente.invalidateQueries({ queryKey: clave })
    void cliente.invalidateQueries({ queryKey: ['categorias'] })
  }
  const crear = useMutation({
    mutationFn: async () =>
      exigir(await api.POST('/api/v1/empresas/{empresaId}/categorias', { params: { path: { empresaId } }, body: { nombre: nombre.trim() } })),
    onSuccess: () => {
      setNombre('')
      recargar()
    },
  })
  const eliminar = useMutation({
    mutationFn: async ({ id, version }: { id: number; version?: number }) => {
      const r = await api.DELETE('/api/v1/empresas/{empresaId}/categorias/{id}', {
        params: { path: { empresaId, id }, query: { version } },
      })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: recargar,
  })
  const categorias = lista.data ?? []
  return (
    <section aria-labelledby="titulo-categorias-empresa" className="space-y-3">
      <h2 id="titulo-categorias-empresa" className="text-2xl font-bold">
        {t('preguntasEmpresa.categorias')}
      </h2>
      <Tarjeta className="space-y-4">
        <p className="text-sm text-texto-suave">{t('preguntasEmpresa.explicacionCategorias')}</p>
        {categorias.length > 0 && (
          <ul className="divide-y divide-borde">
            {categorias.map((c) => (
              <li key={c.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
                <span className="font-semibold">{c.nombre}</span>
                <BotonEliminar deshabilitado={eliminar.isPending} alEliminar={() => eliminar.mutate({ id: c.id!, version: c.version })} />
              </li>
            ))}
          </ul>
        )}
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            crear.mutate()
          }}
        >
          <Campo etiqueta={t('preguntasEmpresa.nuevaCategoria')} className="min-w-0 flex-1">
            <Entrada required maxLength={150} value={nombre} onChange={(e) => setNombre(e.target.value)} />
          </Campo>
          <Boton type="submit" disabled={crear.isPending || !nombre.trim()}>
            <Plus /> {t('preguntasEmpresa.crearCategoria')}
          </Boton>
        </form>
        <ErrorOperacion error={crear.error ?? eliminar.error ?? lista.error} />
      </Tarjeta>
    </section>
  )
}
