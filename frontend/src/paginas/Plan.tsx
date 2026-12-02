import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, CalendarCheck, CalendarDays, CalendarPlus, Plus, Shuffle, TriangleAlert } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { api, descargarFichero, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { BotonEliminar, Campo, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import {
  enlacePracticaTemas,
  fechaCorta,
  POCAS_PREGUNTAS,
  useMisOposiciones,
  usePlanesEstudio,
  type PlanDto,
  type PlanResumen,
} from '@/lib/misOposiciones'
import { zonaUsuario } from '@/lib/repaso'
import { horas } from '@/lib/temporizador'
import { cn } from '@/lib/utils'

/** Planes de estudio del usuario y alta de uno nuevo. */
export function PlanesEstudio() {
  const { t } = useTranslation()
  const planes = usePlanesEstudio()
  const [creando, setCreando] = useState(false)
  const lista = planes.data ?? []
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-extrabold">{t('plan.titulo')}</h1>
        {!creando && lista.length > 0 && (
          <Boton tamano="sm" onClick={() => setCreando(true)}>
            <Plus /> {t('plan.nuevo')}
          </Boton>
        )}
      </div>
      <p className="text-texto-suave">{t('plan.explicacion')}</p>
      <ErrorOperacion error={planes.error} />
      {(creando || (planes.isSuccess && lista.length === 0)) && <NuevoPlan cancelar={lista.length > 0 ? () => setCreando(false) : undefined} />}
      {planes.isPending ? (
        <div aria-busy="true" className="h-32 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : (
        <ul className="space-y-3">
          {lista.map((p) => (
            <li key={p.id}>
              <ResumenPlan plan={p}>
                <div className="flex flex-wrap items-center gap-2">
                  <Boton tamano="sm" comoHijo>
                    <Link to={`/plan/${p.id}`}>{t('plan.verPlan')}</Link>
                  </Boton>
                  <EliminarPlan id={p.id!} />
                </div>
              </ResumenPlan>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** Cabecera de un plan: examen, días que faltan y temas estudiados. */
export function ResumenPlan({ plan: p, children }: { plan: PlanResumen; children?: ReactNode }) {
  const { t } = useTranslation()
  const porcentaje = p.temas ? Math.round(((p.completados ?? 0) / p.temas) * 100) : 0
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="font-bold">{p.oposicionTitulo}</p>
          <p className="text-sm text-texto-suave">{p.convocatoriaTitulo}</p>
        </div>
        <Etiqueta className="bg-marca-suave">
          {(p.diasParaExamen ?? 0) >= 0 ? t('plan.diasParaExamen', { count: p.diasParaExamen ?? 0 }) : t('plan.examenPasado')}
        </Etiqueta>
      </div>
      <p className="text-sm">
        {t('plan.examenEl', { fecha: new Date(`${p.fechaExamen}T12:00:00`).toLocaleDateString('es-ES', { dateStyle: 'long' }) })}
        {' · '}
        {(p.semanaActual ?? 0) >= 1 && (p.semanaActual ?? 0) <= (p.semanas ?? 0)
          ? t('plan.semanaDe', { n: p.semanaActual, total: p.semanas })
          : null}
      </p>
      <div>
        <div className="flex justify-between text-sm">
          <span>{t('plan.estudiados', { n: p.completados ?? 0, total: p.temas ?? 0 })}</span>
          <span>{porcentaje} %</span>
        </div>
        <div role="progressbar" aria-label={t('plan.progreso')} aria-valuemin={0} aria-valuemax={100} aria-valuenow={porcentaje} className="mt-1 h-2 overflow-hidden rounded-full bg-superficie-2">
          <div className="h-full rounded-full bg-marca" style={{ width: `${porcentaje}%` }} />
        </div>
      </div>
      {(p.atrasados ?? 0) > 0 && (
        <p className="flex items-center gap-2 text-sm font-semibold text-fallo">
          <TriangleAlert aria-hidden className="size-4" /> {t('plan.atrasados', { count: p.atrasados ?? 0 })}
        </p>
      )}
      {children}
    </Tarjeta>
  )
}

/** Alta de un plan: oposición (las del usuario primero), convocatoria, fecha del examen y semanas de repaso. */
function NuevoPlan({ cancelar }: { cancelar?: () => void }) {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const mias = useMisOposiciones()
  const todas = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const idsMias = (mias.data ?? []).map((o) => o.id!)
  const opciones = [...(todas.data?.contenido ?? [])].sort((a, b) => Number(idsMias.includes(b.id!)) - Number(idsMias.includes(a.id!)))
  const [elegida, setElegida] = useState<number | null>(null)
  const oposicionId = elegida ?? idsMias[0] ?? null
  const convocatorias = useQuery({
    queryKey: ['convocatorias', oposicionId],
    enabled: oposicionId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones/{id}/convocatorias', { params: { path: { id: oposicionId! } } })),
  })
  // La más reciente primero y, a igual fecha, la de ingreso libre antes que la de promoción interna
  const ordenadas = [...(convocatorias.data ?? [])].sort(
    (a, b) => (b.fechaConvocatoria ?? '').localeCompare(a.fechaConvocatoria ?? '') || Number(a.promocionInterna ?? false) - Number(b.promocionInterna ?? false),
  )
  const [convocatoria, setConvocatoria] = useState<number | null>(null)
  const convocatoriaId = convocatoria ?? ordenadas[0]?.id ?? null
  const [fecha, setFecha] = useState('')
  const [repaso, setRepaso] = useState('2')
  const crear = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/planes-estudio', {
          params: { query: { zona: zonaUsuario() } },
          body: { convocatoriaId: convocatoriaId!, fechaExamen: fecha, semanasRepaso: Number(repaso) },
        }),
      ),
    onSuccess: (p) => {
      void cliente.invalidateQueries({ queryKey: ['planes-estudio'] })
      navegar(`/plan/${p.resumen?.id}`)
    },
  })
  return (
    <Tarjeta>
      <form
        className="space-y-3"
        onSubmit={(e) => {
          e.preventDefault()
          crear.mutate()
        }}
      >
        <h2 className="font-bold">{t('plan.nuevo')}</h2>
        <div className="grid gap-3 sm:grid-cols-2">
          <Campo etiqueta={t('practicar.oposicion')}>
            <Selector required value={oposicionId ?? ''} onChange={(e) => { setElegida(e.target.value ? Number(e.target.value) : null); setConvocatoria(null) }}>
              <option value="">—</option>
              {opciones.map((o) => (
                <option key={o.id} value={o.id}>
                  {o.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
          <Campo etiqueta={t('plan.convocatoria')} ayuda={t('plan.convocatoriaAyuda')}>
            <Selector required value={convocatoriaId ?? ''} disabled={oposicionId === null} onChange={(e) => setConvocatoria(e.target.value ? Number(e.target.value) : null)}>
              {ordenadas.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
          <Campo etiqueta={t('plan.fechaExamen')} ayuda={t('plan.fechaExamenAyuda')}>
            <Entrada type="date" required value={fecha} onChange={(e) => setFecha(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('plan.semanasRepaso')} ayuda={t('plan.semanasRepasoAyuda')}>
            <Entrada type="number" min={0} max={26} required value={repaso} onChange={(e) => setRepaso(e.target.value)} />
          </Campo>
        </div>
        <ErrorOperacion error={crear.error} />
        <div className="flex flex-wrap gap-2">
          <Boton type="submit" disabled={crear.isPending || convocatoriaId === null}>
            <CalendarCheck /> {t('plan.crear')}
          </Boton>
          {cancelar && (
            <Boton type="button" variante="secundario" onClick={cancelar}>
              {t('formulario.cancelar')}
            </Boton>
          )}
        </div>
      </form>
    </Tarjeta>
  )
}

/** Un plan: semanas con sus temas, marcar lo estudiado y cambiar la fecha del examen. */
export function PlanEstudio() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const clave = ['plan-estudio', id]
  const plan = useQuery({
    queryKey: clave,
    queryFn: async () => exigir(await api.GET('/api/v1/planes-estudio/{id}', { params: { path: { id }, query: { zona: zonaUsuario() } } })),
  })
  const alCambiar = (p: PlanDto) => {
    cliente.setQueryData(clave, p)
    void cliente.invalidateQueries({ queryKey: ['planes-estudio'] })
  }
  const marcar = useMutation({
    mutationFn: async ({ temaId, completado }: { temaId: number; completado: boolean }) =>
      exigir(await api.PUT('/api/v1/planes-estudio/{id}/temas/{temaId}', { params: { path: { id, temaId }, query: { zona: zonaUsuario() } }, body: { completado } })),
    onSuccess: alCambiar,
  })
  const calendario = useMutation({
    mutationFn: async () =>
      descargarFichero(`/api/v1/planes-estudio/${id}/calendario?zona=${encodeURIComponent(zonaUsuario() ?? 'Europe/Madrid')}`, `plan-de-estudio-${id}.ics`),
  })
  if (plan.isPending) return <div aria-busy="true" className="h-64 animate-pulse rounded-tarjeta bg-superficie-2" />
  if (plan.isError) return <ErrorOperacion error={plan.error} />
  const p = plan.data
  const r = p.resumen!
  const todos = (p.semanas ?? []).flatMap((s) => s.temas ?? [])
  const sinPreguntas = todos.filter((tm) => (tm.preguntas ?? 0) === 0).length
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Link to="/plan" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft className="size-4" /> {t('plan.titulo')}
      </Link>
      <ResumenPlan plan={r}>
        <div className="flex flex-wrap items-start gap-2">
          <CambiarFecha plan={r} alCambiar={alCambiar} />
          <Boton tamano="sm" variante="secundario" onClick={() => calendario.mutate()} disabled={calendario.isPending} title={t('plan.calendarioAyuda')}>
            <CalendarPlus /> {t('plan.calendario')}
          </Boton>
          <EliminarPlan id={id} alEliminar={() => navegar('/plan')} />
        </div>
        <ErrorOperacion error={calendario.error} />
      </ResumenPlan>
      {sinPreguntas > 0 && (
        <p role="note" className="flex gap-2 rounded-xl bg-acento/10 px-3 py-2 text-sm">
          <TriangleAlert aria-hidden className="mt-0.5 size-4 shrink-0 text-acento" />
          {t('plan.temasSinPreguntas', { count: sinPreguntas, total: todos.length })}
        </p>
      )}
      <ErrorOperacion error={marcar.error} />
      <ol className="space-y-3">
        {(p.semanas ?? []).map((s) => {
          const actual = s.numero === r.semanaActual
          const temas = s.temas ?? []
          const conPreguntas = temas.filter((tm) => (tm.preguntas ?? 0) > 0)
          return (
            <li key={s.numero}>
              <Tarjeta className={cn('space-y-3', actual && 'border-2 border-marca')} aria-current={actual ? 'step' : undefined}>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h2 className="font-bold">
                    {t('plan.semana', { n: s.numero })}{' '}
                    <span className="font-normal text-texto-suave">
                      {fechaCorta(s.inicio)} – {fechaCorta(s.fin)}
                    </span>
                  </h2>
                  <div className="flex flex-wrap gap-1.5">
                    {actual && <Etiqueta className="bg-marca text-marca-contraste">{t('plan.estaSemana')}</Etiqueta>}
                    {s.repaso && <Etiqueta className="bg-acento/20">{t('plan.repaso')}</Etiqueta>}
                  </div>
                </div>
                {temas.length > 0 ? (
                  <ul className="space-y-2">
                    {temas.map((tm) => (
                      <li key={tm.temaId} className="flex flex-wrap items-center gap-x-3 gap-y-1">
                        <label className="flex min-w-0 flex-1 items-start gap-2">
                          <input
                            type="checkbox"
                            className="mt-1 size-4 shrink-0 accent-[var(--marca)]"
                            checked={tm.completado ?? false}
                            disabled={marcar.isPending}
                            onChange={(e) => marcar.mutate({ temaId: tm.temaId!, completado: e.target.checked })}
                          />
                          <span className={cn(tm.completado && 'text-texto-suave line-through')}>
                            {t('plan.tema', { n: tm.numero, titulo: tm.titulo })}
                          </span>
                        </label>
                        {(tm.preguntas ?? 0) === 0 ? (
                          <Etiqueta className="bg-acento/15">{t('plan.sinPreguntas')}</Etiqueta>
                        ) : (
                          <>
                            <span className="text-xs text-texto-suave">
                              {t('plan.vistas', { count: tm.preguntas ?? 0, vistas: tm.vistas ?? 0 })}
                              {(tm.respondidas ?? 0) > 0 &&
                                ` · ${t('plan.acierto', { porcentaje: Math.round(((tm.aciertos ?? 0) / (tm.respondidas ?? 1)) * 100) })}`}
                              {(tm.preguntas ?? 0) < POCAS_PREGUNTAS && ` · ${t('plan.pocas')}`}
                              {(tm.minutosEstudio ?? 0) > 0 && ` · ${t('plan.estudiado', { tiempo: horas(tm.minutosEstudio ?? 0) })}`}
                            </span>
                            <Link to={enlacePracticaTemas(r.oposicionId, [tm.temaId!])} className="text-xs font-semibold text-marca underline">
                              {t('plan.practicarTema')}
                            </Link>
                          </>
                        )}
                        <Link to={`/estudio?tema=${tm.temaId}`} className="text-xs font-semibold text-marca underline">
                          {t('plan.estudiarTema')}
                        </Link>
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="text-sm text-texto-suave">{s.repaso ? t('plan.semanaRepaso') : t('plan.semanaLibre')}</p>
                )}
                <div className="flex flex-wrap gap-2">
                  {conPreguntas.length > 0 && (
                    <Boton tamano="sm" variante={actual ? 'principal' : 'secundario'} comoHijo>
                      <Link to={enlacePracticaTemas(r.oposicionId, conPreguntas.map((tm) => tm.temaId!))}>
                        <Shuffle /> {t('plan.practicarSemana')}
                      </Link>
                    </Boton>
                  )}
                  {s.repaso && (
                    <Boton tamano="sm" variante="secundario" comoHijo>
                      <Link to={`/oposiciones/${r.oposicionId}#examenes`}>{t('plan.hacerSimulacro')}</Link>
                    </Boton>
                  )}
                </div>
              </Tarjeta>
            </li>
          )
        })}
      </ol>
    </div>
  )
}

/** Borrar un plan (con confirmación): desaparece con sus temas marcados. */
function EliminarPlan({ id, alEliminar }: { id: number; alEliminar?: () => void }) {
  const cliente = useQueryClient()
  const eliminar = useMutation({
    mutationFn: async () => {
      // 204 sin cuerpo: solo hay que comprobar el error
      const r = await api.DELETE('/api/v1/planes-estudio/{id}', { params: { path: { id } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      cliente.removeQueries({ queryKey: ['plan-estudio', id] })
      void cliente.invalidateQueries({ queryKey: ['planes-estudio'] })
      alEliminar?.()
    },
  })
  return (
    <span className="inline-flex flex-wrap items-center gap-2">
      <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />
      <ErrorOperacion error={eliminar.error} />
    </span>
  )
}

/** Cambiar la fecha del examen o las semanas de repaso: los temas pendientes se reparten de nuevo. */
function CambiarFecha({ plan, alCambiar }: { plan: PlanResumen; alCambiar: (p: PlanDto) => void }) {
  const { t } = useTranslation()
  const [abierto, setAbierto] = useState(false)
  const [fecha, setFecha] = useState(plan.fechaExamen ?? '')
  const [repaso, setRepaso] = useState(String(plan.semanasRepaso ?? 2))
  const cambiar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.PUT('/api/v1/planes-estudio/{id}', {
          params: { path: { id: plan.id! }, query: { zona: zonaUsuario() } },
          body: { fechaExamen: fecha, semanasRepaso: Number(repaso) },
        }),
      ),
    onSuccess: (p) => {
      alCambiar(p)
      setAbierto(false)
    },
  })
  if (!abierto)
    return (
      <Boton tamano="sm" variante="secundario" onClick={() => setAbierto(true)}>
        <CalendarDays /> {t('plan.cambiarFecha')}
      </Boton>
    )
  return (
    <form
      className="space-y-3 border-t border-borde pt-3"
      onSubmit={(e) => {
        e.preventDefault()
        cambiar.mutate()
      }}
    >
      <div className="grid gap-3 sm:grid-cols-2">
        <Campo etiqueta={t('plan.fechaExamen')}>
          <Entrada type="date" required value={fecha} onChange={(e) => setFecha(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('plan.semanasRepaso')}>
          <Entrada type="number" min={0} max={26} required value={repaso} onChange={(e) => setRepaso(e.target.value)} />
        </Campo>
      </div>
      <p className="text-xs text-texto-suave">{t('plan.cambiarAyuda')}</p>
      <ErrorOperacion error={cambiar.error} />
      <div className="flex gap-2">
        <Boton type="submit" tamano="sm" disabled={cambiar.isPending}>
          {t('plan.repartir')}
        </Boton>
        <Boton type="button" tamano="sm" variante="secundario" onClick={() => setAbierto(false)}>
          {t('formulario.cancelar')}
        </Boton>
      </div>
    </form>
  )
}
