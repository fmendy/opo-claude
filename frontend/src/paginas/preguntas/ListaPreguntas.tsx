import { useQuery } from '@tanstack/react-query'
import { FileUp, Plus, Search } from 'lucide-react'
import { useDeferredValue, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Casilla, Entrada, Paginador, SelectorCatalogo } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'

const TAMANO = 20

/**
 * Lista de preguntas: las propias ({@code modo="mias"}) o, para administradores, las de
 * cualquier autor con búsqueda por texto ({@code modo="admin"}).
 */
export function ListaPreguntas({ modo }: { modo: 'mias' | 'admin' }) {
  const { t } = useTranslation()
  const [estado, setEstado] = useState('')
  const [vigencia, setVigencia] = useState(false)
  const [texto, setTexto] = useState('')
  const [pagina, setPagina] = useState(0)
  const busqueda = useDeferredValue(texto.trim())
  const base = modo === 'admin' ? '/admin/preguntas' : '/mis-preguntas'

  const lista = useQuery({
    queryKey: [modo === 'admin' ? 'admin-preguntas' : 'mis-preguntas', estado, busqueda, vigencia, pagina],
    placeholderData: (anterior) => anterior,
    queryFn: async () => {
      const query = { estado: estado || undefined, vigencia, pagina, tamano: TAMANO }
      return modo === 'admin'
        ? exigir(await api.GET('/api/v1/admin/preguntas', { params: { query: { ...query, texto: busqueda || undefined } } }))
        : exigir(await api.GET('/api/v1/preguntas', { params: { query } }))
    },
  })
  const filas = lista.data?.contenido ?? []

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-extrabold">{modo === 'admin' ? t('editor.todas') : t('nav.misPreguntas')}</h1>
        <div className="flex flex-wrap gap-2">
          {modo === 'mias' && (
            <Boton comoHijo variante="secundario" tamano="sm">
              <Link to="/importar">
                <FileUp /> {t('nav.importar')}
              </Link>
            </Boton>
          )}
          <Boton comoHijo tamano="sm">
            <Link to={`${base}/nueva`}>
              <Plus /> {t('editor.nueva')}
            </Link>
          </Boton>
        </div>
      </div>

      <div className="flex flex-wrap gap-3">
        {modo === 'admin' && (
          <label className="relative min-w-0 flex-1 basis-60">
            <Search aria-hidden className="absolute left-3 top-2.5 size-5 text-texto-suave" />
            <Entrada
              className="pl-10"
              value={texto}
              placeholder={t('editor.buscarEnunciado')}
              aria-label={t('editor.buscarEnunciado')}
              onChange={(e) => {
                setTexto(e.target.value)
                setPagina(0)
              }}
            />
          </label>
        )}
        <SelectorCatalogo
          catalogo="estado-pregunta"
          aria-label={t('editor.filtrarEstado')}
          className="w-auto"
          vacio={t('editor.todosEstados')}
          valor={estado}
          cambiar={(v) => {
            setEstado(v)
            setPagina(0)
          }}
        />
        <Casilla
          etiqueta={t('editor.soloVigencia')}
          checked={vigencia}
          onChange={(e) => {
            setVigencia(e.target.checked)
            setPagina(0)
          }}
        />
      </div>

      {lista.isPending ? (
        <div aria-busy="true" className="h-60 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : lista.isError ? (
        <Tarjeta className="text-fallo">{lista.error.message}</Tarjeta>
      ) : filas.length === 0 ? (
        <Tarjeta className="text-center text-texto-suave">{modo === 'admin' ? t('editor.sinResultados') : t('editor.sinPreguntas')}</Tarjeta>
      ) : (
        <ul className={cn('space-y-2', lista.isPlaceholderData && 'opacity-60')}>
          {filas.map((p) => (
            <li key={p.id}>
              <Link
                to={`${base}/${p.id}`}
                className="block rounded-tarjeta border border-borde bg-superficie p-4 shadow-tarjeta hover:border-marca/50"
              >
                <div className="mb-1 flex flex-wrap items-center gap-2 text-xs">
                  <Etiqueta className={cn(p.estado === 'EN_REVISION' && 'bg-fallo-suave', p.estado === 'BORRADOR' && 'bg-superficie-2')}>
                    {t(`editor.estados.${p.estado}`, { defaultValue: p.estado })}
                  </Etiqueta>
                  {p.revisionVigencia && <Etiqueta className="bg-acento/25">{t('editor.revisarVigencia')}</Etiqueta>}
                  {p.obsoleta && <Etiqueta className="bg-fallo-suave">{t('editor.obsoleta')}</Etiqueta>}
                  <span className="text-texto-suave">
                    {t(`editor.tipos.${p.tipo}`)} · {t('editor.version', { n: p.numeroVersion })}
                    {p.fechaModificacion && ` · ${new Date(p.fechaModificacion).toLocaleDateString('es-ES')}`}
                  </span>
                </div>
                <p className="line-clamp-2 font-semibold">{p.enunciado}</p>
              </Link>
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}
