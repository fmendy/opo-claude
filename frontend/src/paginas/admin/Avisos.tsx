import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, BotonEliminar, Campo, Casilla, Entrada, ErrorOperacion, Paginador } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { aFechaLocal, deFechaLocal } from '@/lib/avisos'
import { CabeceraAdmin } from './CabeceraAdmin'

type Aviso = components['schemas']['AvisoAdminDto']
const COLOR_ESTADO: Record<string, string> = { VIGENTE: 'bg-acierto-suave', PROGRAMADO: 'bg-marca-suave', CADUCADO: 'bg-superficie-2' }
const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')

/** Avisos generales: mensajes que la web muestra a todos entre dos fechas. */
export function AdminAvisos() {
  const { t } = useTranslation()
  const [pagina, setPagina] = useState(0)
  const [editando, setEditando] = useState<Aviso | 'nuevo' | null>(null)
  const lista = useQuery({
    queryKey: ['admin', 'avisos', pagina],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/avisos', { params: { query: { pagina, tamano: 20 } } })),
  })
  const avisos = lista.data?.contenido ?? []
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('adminAvisos.titulo')}>
        {editando === null && (
          <Boton tamano="sm" onClick={() => setEditando('nuevo')}>
            <Plus /> {t('adminAvisos.nuevo')}
          </Boton>
        )}
      </CabeceraAdmin>
      <p className="text-sm text-texto-suave">{t('adminAvisos.explicacion')}</p>
      {editando !== null && (
        <FormularioAviso
          key={editando === 'nuevo' ? 'nuevo' : editando.id}
          aviso={editando === 'nuevo' ? undefined : editando}
          cerrar={() => setEditando(null)}
        />
      )}
      <ErrorOperacion error={lista.error} />
      {lista.isPending ? (
        <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : avisos.length === 0 ? (
        <Tarjeta>{t('adminAvisos.vacia')}</Tarjeta>
      ) : (
        <ul className="space-y-3">
          {avisos.map((a) => (
            <li key={a.id}>
              <FichaAviso aviso={a} editar={() => setEditando(a)} />
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function FichaAviso({ aviso: a, editar }: { aviso: Aviso; editar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const eliminar = useMutation({
    mutationFn: async () => {
      // 204 sin cuerpo: solo hay que comprobar el error
      const r = await api.DELETE('/api/v1/admin/avisos/{id}', { params: { path: { id: a.id! }, query: { version: a.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['admin', 'avisos'] })
      void cliente.invalidateQueries({ queryKey: ['avisos'] })
    },
  })
  return (
    <Tarjeta className="space-y-2">
      <div className="flex flex-wrap items-center gap-2">
        <Etiqueta className={COLOR_ESTADO[a.estado ?? ''] ?? ''}>{t(`adminAvisos.estados.${a.estado}`)}</Etiqueta>
        {a.importante && <Etiqueta className="bg-fallo-suave text-fallo">{t('adminAvisos.importante')}</Etiqueta>}
        <span className="text-sm text-texto-suave">{t('adminAvisos.periodo', { inicio: fecha(a.fechaInicio), fin: fecha(a.fechaFin) })}</span>
      </div>
      <p className="whitespace-pre-line">{a.texto}</p>
      <div className="flex flex-wrap items-center gap-2">
        <Boton tamano="sm" variante="secundario" onClick={editar}>
          <Pencil /> {t('adminAvisos.editar')}
        </Boton>
        <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />
      </div>
      <ErrorOperacion error={eliminar.error} />
    </Tarjeta>
  )
}

function FormularioAviso({ aviso, cerrar }: { aviso?: Aviso; cerrar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [texto, setTexto] = useState(aviso?.texto ?? '')
  const [importante, setImportante] = useState(aviso?.importante ?? false)
  const [inicio, setInicio] = useState(() => aFechaLocal(aviso?.fechaInicio ?? new Date()))
  const [fin, setFin] = useState(() => (aviso?.fechaFin ? aFechaLocal(aviso.fechaFin) : ''))
  const guardar = useMutation({
    mutationFn: async () => {
      const body = { texto: texto.trim(), importante, fechaInicio: deFechaLocal(inicio), fechaFin: deFechaLocal(fin), version: aviso?.version }
      return aviso
        ? exigir(await api.PUT('/api/v1/admin/avisos/{id}', { params: { path: { id: aviso.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/avisos', { body }))
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['admin', 'avisos'] })
      void cliente.invalidateQueries({ queryKey: ['avisos'] })
      cerrar()
    },
  })
  return (
    <Tarjeta>
      <form
        className="space-y-3"
        onSubmit={(e) => {
          e.preventDefault()
          guardar.mutate()
        }}
      >
        <h2 className="font-bold">{aviso ? t('adminAvisos.editar') : t('adminAvisos.nuevo')}</h2>
        <Campo etiqueta={t('adminAvisos.texto')} ayuda={t('adminAvisos.ayudaTexto')}>
          <AreaTexto required maxLength={500} rows={3} value={texto} onChange={(e) => setTexto(e.target.value)} />
        </Campo>
        <div className="grid gap-3 sm:grid-cols-2">
          <Campo etiqueta={t('adminAvisos.inicio')}>
            <Entrada type="datetime-local" required value={inicio} onChange={(e) => setInicio(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('adminAvisos.fin')}>
            <Entrada type="datetime-local" required min={inicio} value={fin} onChange={(e) => setFin(e.target.value)} />
          </Campo>
        </div>
        <Casilla etiqueta={t('adminAvisos.marcarImportante')} checked={importante} onChange={(e) => setImportante(e.target.checked)} />
        <ErrorOperacion error={guardar.error} />
        <div className="flex flex-wrap gap-2">
          <Boton type="submit" disabled={guardar.isPending}>
            {t('adminAvisos.guardar')}
          </Boton>
          <Boton type="button" variante="secundario" onClick={cerrar}>
            {t('adminAvisos.cancelar')}
          </Boton>
        </div>
      </form>
    </Tarjeta>
  )
}
