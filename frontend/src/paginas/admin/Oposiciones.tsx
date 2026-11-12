import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Save } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, Campo, Casilla, Entrada, ErrorOperacion, Guardado, Paginador, SelectorCatalogo } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Oposicion = components['schemas']['OposicionDto']

/** Lista de oposiciones (también inactivas) y alta de una nueva. */
export function AdminOposiciones() {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const [pagina, setPagina] = useState(0)
  const [creando, setCreando] = useState(false)
  const lista = useQuery({
    queryKey: ['admin-oposiciones', pagina],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/oposiciones', { params: { query: { pagina, tamano: 20 } } })),
  })

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('admin.oposiciones')}>
        {!creando && (
          <Boton tamano="sm" onClick={() => setCreando(true)}>
            <Plus /> {t('admin.nuevaOposicion')}
          </Boton>
        )}
      </CabeceraAdmin>
      {creando && (
        <Tarjeta>
          <FormularioOposicion
            alGuardar={(o) => void navegar(`/admin/oposiciones/${o.id}`)}
            alCancelar={() => setCreando(false)}
          />
        </Tarjeta>
      )}
      {lista.isError && <Tarjeta className="text-fallo">{lista.error.message}</Tarjeta>}
      <ul className="space-y-2">
        {lista.data?.contenido?.map((o) => (
          <li key={o.id}>
            <Link to={`/admin/oposiciones/${o.id}`} className="flex items-center gap-3 rounded-tarjeta border border-borde bg-superficie p-4 shadow-tarjeta hover:border-marca/50">
              <Etiqueta>{o.nivel}</Etiqueta>
              <span className="flex-1 font-semibold">{o.titulo}</span>
              {!o.activa && <span className="text-xs text-texto-suave">{t('admin.inactiva')}</span>}
            </Link>
          </li>
        ))}
      </ul>
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

/** Datos de una oposición: crea si no se pasa {@code oposicion}, modifica si se pasa. */
export function FormularioOposicion({
  oposicion,
  alGuardar,
  alCancelar,
}: {
  oposicion?: Oposicion
  alGuardar?: (o: Oposicion) => void
  alCancelar?: () => void
}) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [titulo, setTitulo] = useState(oposicion?.titulo ?? '')
  const [descripcion, setDescripcion] = useState(oposicion?.descripcion ?? '')
  const [nivel, setNivel] = useState(oposicion?.nivel ?? 'C2')
  const [activa, setActiva] = useState(oposicion?.activa ?? true)
  const [guardado, setGuardado] = useState(false)

  const guardar = useMutation({
    mutationFn: async () => {
      const body = { titulo: titulo.trim(), descripcion: descripcion.trim() || undefined, nivel, activa, version: oposicion?.version }
      return oposicion
        ? exigir(await api.PUT('/api/v1/admin/oposiciones/{id}', { params: { path: { id: oposicion.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/oposiciones', { body }))
    },
    onSuccess: (o) => {
      setGuardado(true)
      void cliente.invalidateQueries({ queryKey: ['admin-oposiciones'] })
      void cliente.invalidateQueries({ queryKey: ['oposiciones'] })
      alGuardar?.(o)
    },
  })

  function enviar(e: FormEvent) {
    e.preventDefault()
    setGuardado(false)
    guardar.mutate()
  }

  return (
    <form onSubmit={enviar} className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-[1fr_10rem]">
        <Campo etiqueta={t('admin.titulo')}>
          <Entrada required maxLength={200} value={titulo} onChange={(e) => setTitulo(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('admin.nivel')}>
          <SelectorCatalogo catalogo="nivel-oposicion" valor={nivel} cambiar={setNivel} />
        </Campo>
      </div>
      <Campo etiqueta={t('admin.descripcion')}>
        <AreaTexto rows={3} maxLength={10000} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
      </Campo>
      <Casilla etiqueta={t('admin.activaAyuda')} checked={activa} onChange={(e) => setActiva(e.target.checked)} />
      <ErrorOperacion error={guardar.error} />
      <div className="flex flex-wrap items-center gap-3">
        <Boton type="submit" disabled={guardar.isPending || !titulo.trim()}>
          <Save /> {oposicion ? t('formulario.guardar') : t('admin.crear')}
        </Boton>
        {alCancelar && (
          <Boton type="button" variante="fantasma" onClick={alCancelar}>
            {t('formulario.cancelar')}
          </Boton>
        )}
        <Guardado visible={guardado && !!oposicion} />
      </div>
    </form>
  )
}
