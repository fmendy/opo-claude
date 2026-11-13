import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { ListaSeleccion } from '@/componentes/ListaSeleccion'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Guardado, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { claveGrupo, type Grupo } from '@/lib/grupos'
import { cn } from '@/lib/utils'

const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')
/** Valor de un campo datetime-local (hora local) en ISO UTC. */
const aIso = (local: string) => (local ? new Date(local).toISOString() : undefined)

/** Plantillas asignadas al grupo con su plazo (plan §4.7). */
export function ExamenesAsignados({ grupo }: { grupo: Grupo }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const id = grupo.id!
  const [plantillaId, setPlantillaId] = useState('')
  const [apertura, setApertura] = useState('')
  const [cierre, setCierre] = useState('')
  const clave = [...claveGrupo(id), 'plantillas']
  const asignadas = useQuery({
    queryKey: clave,
    queryFn: async () => exigir(await api.GET('/api/v1/grupos/{id}/plantillas', { params: { path: { id } } })),
  })
  const plantillas = useQuery({
    queryKey: ['empresas', grupo.empresaId, 'plantillas'],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/empresas/{empresaId}/plantillas', { params: { path: { empresaId: grupo.empresaId! } } })),
  })
  const asignar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/grupos/{id}/plantillas', {
          params: { path: { id } },
          body: { plantillaId: Number(plantillaId), apertura: aIso(apertura), cierre: aIso(cierre) },
        }),
      ),
    onSuccess: () => {
      setPlantillaId('')
      setApertura('')
      setCierre('')
      void cliente.invalidateQueries({ queryKey: clave })
    },
  })
  const quitar = useMutation({
    mutationFn: async (asignacionId: number) => {
      const r = await api.DELETE('/api/v1/grupos/{id}/plantillas/{asignacionId}', { params: { path: { id, asignacionId } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => void cliente.invalidateQueries({ queryKey: clave }),
  })
  const lista = asignadas.data ?? []
  return (
    <section aria-labelledby="titulo-asignados" className="space-y-3">
      <h2 id="titulo-asignados" className="text-2xl font-bold">
        {t('grupo.examenesAsignados')}
      </h2>
      <Tarjeta className="space-y-4">
        <p className="text-sm text-texto-suave">{t('grupo.explicacionAsignados')}</p>
        {lista.length === 0 ? (
          <p className="text-sm">{t('grupo.sinAsignados')}</p>
        ) : (
          <ul className="divide-y divide-borde">
            {lista.map((a) => (
              <li key={a.id} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
                <span className="min-w-0">
                  <span className="font-semibold">{a.titulo}</span>{' '}
                  <Etiqueta className={cn(a.plazo === 'ABIERTA' && 'bg-acierto-suave', a.plazo === 'CERRADA' && 'bg-superficie-2')}>
                    {t(`grupo.plazos.${a.plazo}`)}
                  </Etiqueta>
                  <span className="block text-xs text-texto-suave">
                    {!a.apertura && !a.cierre
                      ? t('grupo.sinPlazo')
                      : t('grupo.desdeHasta', { desde: fecha(a.apertura) || t('grupo.sinFecha'), hasta: fecha(a.cierre) || t('grupo.sinFecha') })}
                  </span>
                </span>
                <Boton tamano="sm" variante="fantasma" disabled={quitar.isPending} onClick={() => quitar.mutate(a.id!)}>
                  <X /> {t('grupo.cancelarInvitacion')}
                </Boton>
              </li>
            ))}
          </ul>
        )}
        <form
          className="grid gap-3 sm:grid-cols-2"
          onSubmit={(e) => {
            e.preventDefault()
            asignar.mutate()
          }}
        >
          <Campo etiqueta={t('grupo.plantilla')} className="sm:col-span-2">
            <Selector required value={plantillaId} onChange={(e) => setPlantillaId(e.target.value)}>
              <option value="">{t('grupo.elegirPlantilla')}</option>
              {(plantillas.data ?? []).map((p) => (
                <option key={p.id} value={p.id}>
                  {p.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
          <Campo etiqueta={t('grupo.apertura')} ayuda={t('grupo.ayudaFechas')}>
            <Entrada type="datetime-local" value={apertura} onChange={(e) => setApertura(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('grupo.cierre')}>
            <Entrada type="datetime-local" value={cierre} onChange={(e) => setCierre(e.target.value)} />
          </Campo>
          <div className="flex flex-wrap items-center gap-3 sm:col-span-2">
            <Boton type="submit" disabled={asignar.isPending || !plantillaId}>
              <Plus /> {t('grupo.asignar')}
            </Boton>
            <Link to={`/examenes/plantillas/nueva?empresa=${grupo.empresaId}`} className="text-sm font-semibold text-marca underline">
              {t('grupo.crearPlantilla')}
            </Link>
          </div>
        </form>
        <ErrorOperacion error={asignar.error ?? quitar.error ?? asignadas.error} />
      </Tarjeta>
    </section>
  )
}

/** Categorías favoritas del grupo: globales o de la empresa. */
export function Favoritas({ grupo }: { grupo: Grupo }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const id = grupo.id!
  const [elegidas, setElegidas] = useState<number[]>([...(grupo.categoriaFavoritaIds ?? [])])
  const categorias = useQuery({ queryKey: ['categorias'], queryFn: async () => exigir(await api.GET('/api/v1/categorias')) })
  const guardar = useMutation({
    mutationFn: async () =>
      exigir(await api.PUT('/api/v1/grupos/{id}/favoritas', { params: { path: { id } }, body: { categoriaIds: elegidas } })),
    onSuccess: () => void cliente.invalidateQueries({ queryKey: claveGrupo(id) }),
  })
  const elementos = (categorias.data ?? [])
    .filter((c) => c.empresaId == null || c.empresaId === grupo.empresaId)
    .map((c) => ({ id: c.id!, nombre: c.nombre ?? '' }))
  return (
    <section aria-labelledby="titulo-favoritas" className="space-y-3">
      <h2 id="titulo-favoritas" className="text-2xl font-bold">
        {t('grupo.favoritas')}
      </h2>
      <Tarjeta className="space-y-3">
        <p className="text-sm text-texto-suave">{t('grupo.explicacionFavoritas')}</p>
        <ListaSeleccion titulo={t('grupo.favoritas')} textoVacio={t('grupo.ningunaFavorita')} elementos={elementos} elegidos={elegidas} cambiar={setElegidas} />
        <div className="flex items-center gap-3">
          <Boton type="button" disabled={guardar.isPending} onClick={() => guardar.mutate()}>
            {t('grupo.guardarFavoritas')}
          </Boton>
          <Guardado visible={guardar.isSuccess} />
        </div>
        <ErrorOperacion error={guardar.error} />
      </Tarjeta>
    </section>
  )
}
