import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Check, Pencil, ShieldCheck, Trash2, Undo2 } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'

type Detalle = components['schemas']['DetalleRevision']
type Pregunta = components['schemas']['PreguntaDetalle']
type Resolucion = 'DESCARTADO' | 'CORREGIDA' | 'RETIRADA'

const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')

/** Cola de revisión del administrador (plan §7.4). */
export function Revision() {
  const { t } = useTranslation()
  const [elegida, setElegida] = useState<number | null>(null)
  const cola = useQuery({
    queryKey: ['revision', 'cola'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/revision', { params: { query: { tamano: 50 } } })),
  })

  if (elegida !== null) return <DetalleRevision preguntaId={elegida} volver={() => setElegida(null)} />

  const elementos = cola.data?.contenido ?? []
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('revision.titulo')}</h1>
      <p className="text-texto-suave">{t('revision.explicacion')}</p>
      {cola.isPending ? (
        <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : cola.isError ? (
        <Tarjeta className="text-fallo">{cola.error.message}</Tarjeta>
      ) : elementos.length === 0 ? (
        <Tarjeta className="flex items-center gap-3">
          <ShieldCheck aria-hidden className="size-8 text-acierto" />
          <p className="font-semibold">{t('revision.vacia')}</p>
        </Tarjeta>
      ) : (
        <ul className="space-y-3">
          {elementos.map((e) => (
            <li key={e.preguntaId}>
              <button
                type="button"
                onClick={() => setElegida(e.preguntaId!)}
                className="block w-full rounded-tarjeta border border-borde bg-superficie p-4 text-left shadow-tarjeta hover:border-marca/50"
              >
                <div className="mb-2 flex flex-wrap items-center gap-2 text-xs">
                  <Etiqueta className={cn(e.estado === 'EN_REVISION' && 'bg-fallo-suave')}>
                    {t(`revision.estados.${e.estado}`, { defaultValue: e.estado })}
                  </Etiqueta>
                  <span className="font-semibold">{t('revision.nReportes', { count: e.reportesSinResolver })}</span>
                  <span className="text-texto-suave">· {t('revision.desde', { fecha: fecha(e.primerReporte) })}</span>
                </div>
                <p className="line-clamp-2 font-semibold">{e.enunciado}</p>
                <p className="mt-1 text-sm text-texto-suave">
                  {(e.motivos ?? []).map((m) => `${t(`reporte.motivos.${m.motivo}`, { defaultValue: m.motivo })} (${m.total})`).join(' · ')}
                </p>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function DetalleRevision({ preguntaId, volver }: { preguntaId: number; volver: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [nota, setNota] = useState('')
  const [editando, setEditando] = useState(false)
  const [confirmarRetirada, setConfirmarRetirada] = useState(false)

  const detalle = useQuery({
    queryKey: ['revision', 'detalle', preguntaId],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/revision/preguntas/{id}', { params: { path: { id: preguntaId } } })),
  })

  const resolver = useMutation({
    mutationFn: async ({ resolucion, version }: { resolucion: Resolucion; version: number }) =>
      exigir(
        await api.POST('/api/v1/admin/revision/preguntas/{id}/resolver', {
          params: { path: { id: preguntaId } },
          body: { resolucion, nota: nota.trim() || undefined, version },
        }),
      ),
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['revision'] })
      volver()
    },
  })

  if (detalle.isPending) return <div aria-busy="true" className="mx-auto h-80 max-w-3xl animate-pulse rounded-tarjeta bg-superficie-2" />
  if (detalle.isError) return <Tarjeta className="mx-auto max-w-3xl text-fallo">{detalle.error.message}</Tarjeta>

  const { pregunta, reportes = [] } = detalle.data as Detalle
  const p = pregunta!
  const pendientes = reportes.filter((r) => r.estado !== 'RESUELTO')
  const resueltos = reportes.filter((r) => r.estado === 'RESUELTO')

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Boton variante="fantasma" tamano="sm" onClick={volver}>
        <ArrowLeft /> {t('revision.volver')}
      </Boton>

      <Tarjeta className="space-y-4">
        <div className="flex flex-wrap items-center gap-2 text-xs">
          <Etiqueta>{t(`revision.estados.${p.estado}`, { defaultValue: p.estado })}</Etiqueta>
          <span className="text-texto-suave">{t('revision.versionActual', { n: p.numeroVersion })}</span>
        </div>
        {editando ? (
          <EditorCorreccion
            pregunta={p}
            cancelar={() => setEditando(false)}
            alGuardar={(version) => {
              setEditando(false)
              void cliente.invalidateQueries({ queryKey: ['revision', 'detalle', preguntaId] })
              resolver.mutate({ resolucion: 'CORREGIDA', version })
            }}
          />
        ) : (
          <>
            <h2 className="whitespace-pre-line text-xl font-semibold">{p.enunciado}</h2>
            <ul className="space-y-2">
              {(p.opciones ?? []).map((o) => (
                <li
                  key={o.id}
                  className={cn(
                    'flex items-center gap-2 rounded-xl border px-3 py-2',
                    o.correcta ? 'border-acierto bg-acierto-suave' : 'border-borde',
                  )}
                >
                  {o.correcta && <Check aria-label={t('revision.correcta')} className="size-4 shrink-0 text-acierto" />}
                  <span>{o.texto}</span>
                </li>
              ))}
            </ul>
            {p.explicacion && <p className="whitespace-pre-line rounded-xl bg-superficie-2 p-3 text-sm">{p.explicacion}</p>}
          </>
        )}
      </Tarjeta>

      <Tarjeta className="space-y-3">
        <h2 className="text-lg font-bold">{t('revision.pendientes', { count: pendientes.length })}</h2>
        <ListaReportes reportes={pendientes} />
        {resueltos.length > 0 && (
          <details>
            <summary className="cursor-pointer text-sm font-semibold text-marca">
              {t('revision.resueltos', { count: resueltos.length })}
            </summary>
            <div className="mt-2">
              <ListaReportes reportes={resueltos} />
            </div>
          </details>
        )}
      </Tarjeta>

      {pendientes.length > 0 && !editando && (
        <Tarjeta className="space-y-3">
          <h2 className="text-lg font-bold">{t('revision.resolver')}</h2>
          <label className="block text-sm font-semibold">
            {t('revision.nota')}
            <textarea
              value={nota}
              maxLength={1000}
              rows={2}
              onChange={(e) => setNota(e.target.value)}
              className="mt-1 block w-full rounded-xl border border-borde bg-superficie p-3 font-normal"
            />
          </label>
          {resolver.isError && (
            <p role="alert" className="text-sm text-fallo">
              {resolver.error.message}
            </p>
          )}
          <div className="flex flex-wrap gap-2">
            <Boton variante="secundario" disabled={resolver.isPending} onClick={() => resolver.mutate({ resolucion: 'DESCARTADO', version: p.version! })}>
              <Undo2 /> {t('revision.descartar')}
            </Boton>
            <Boton variante="secundario" disabled={resolver.isPending} onClick={() => setEditando(true)}>
              <Pencil /> {t('revision.corregir')}
            </Boton>
            {confirmarRetirada ? (
              <Boton variante="peligro" disabled={resolver.isPending} onClick={() => resolver.mutate({ resolucion: 'RETIRADA', version: p.version! })}>
                <Trash2 /> {t('revision.confirmarRetirar')}
              </Boton>
            ) : (
              <Boton variante="fantasma" className="text-fallo" onClick={() => setConfirmarRetirada(true)}>
                <Trash2 /> {t('revision.retirar')}
              </Boton>
            )}
          </div>
          <p className="text-xs text-texto-suave">{t('revision.ayuda')}</p>
        </Tarjeta>
      )}
    </div>
  )
}

function ListaReportes({ reportes }: { reportes: NonNullable<Detalle['reportes']> }) {
  const { t } = useTranslation()
  if (reportes.length === 0) return <p className="text-sm text-texto-suave">{t('revision.sinPendientes')}</p>
  return (
    <ul className="divide-y divide-borde">
      {reportes.map((r) => (
        <li key={r.id} className="space-y-1 py-2 text-sm">
          <p>
            <strong>{t(`reporte.motivos.${r.motivo}`, { defaultValue: r.motivo })}</strong>{' '}
            <span className="text-texto-suave">
              · {r.nick ?? t('revision.anonimizado')} · v{r.numeroVersion} · {fecha(r.fecha)}
            </span>
          </p>
          {r.comentario && <p className="whitespace-pre-line">{r.comentario}</p>}
          {r.resolucion && (
            <p className="text-texto-suave">
              {t(`revision.resoluciones.${r.resolucion}`, { defaultValue: r.resolucion })}
              {r.notaResolucion ? `: ${r.notaResolucion}` : ''}
            </p>
          )}
        </li>
      ))}
    </ul>
  )
}

/**
 * Edición rápida del contenido para resolver como «corregida»: guarda una versión nueva
 * (manteniendo temas, categorías, origen y fundamento) y después resuelve con ella.
 */
function EditorCorreccion({
  pregunta,
  cancelar,
  alGuardar,
}: {
  pregunta: Pregunta
  cancelar: () => void
  alGuardar: (version: number) => void
}) {
  const { t } = useTranslation()
  const [enunciado, setEnunciado] = useState(pregunta.enunciado ?? '')
  const [explicacion, setExplicacion] = useState(pregunta.explicacion ?? '')
  const [opciones, setOpciones] = useState(
    (pregunta.opciones ?? []).map((o) => ({ texto: o.texto ?? '', correcta: !!o.correcta, posicionFija: !!o.posicionFija })),
  )

  const guardar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.PUT('/api/v1/preguntas/{id}', {
          params: { path: { id: pregunta.id! } },
          body: {
            tipo: pregunta.tipo,
            enunciado,
            explicacion: explicacion.trim() || undefined,
            opciones,
            categoriaIds: (pregunta.categorias ?? []).map((c) => c.id!),
            temaIds: (pregunta.temas ?? []).map((tm) => tm.id!),
            origen: pregunta.origen,
            detalleOrigen: pregunta.detalleOrigen,
            fundamentos: (pregunta.fundamentos ?? []).map((f) => ({ normaId: f.normaId!, articulo: f.articulo, url: f.url })),
            version: pregunta.version,
          },
        }),
      ),
    onSuccess: (p) => alGuardar(p.version!),
  })

  return (
    <form
      className="space-y-3"
      onSubmit={(e) => {
        e.preventDefault()
        guardar.mutate()
      }}
    >
      <label className="block text-sm font-semibold">
        {t('revision.enunciado')}
        <textarea
          value={enunciado}
          required
          minLength={10}
          rows={3}
          onChange={(e) => setEnunciado(e.target.value)}
          className="mt-1 block w-full rounded-xl border border-borde bg-superficie p-3 font-normal"
        />
      </label>
      {opciones.length > 0 && (
        <fieldset className="space-y-2">
          <legend className="text-sm font-semibold">{t('revision.opciones')}</legend>
          {opciones.map((o, i) => (
            <div key={i} className="flex items-center gap-2">
              <input
                type="radio"
                name="correcta"
                checked={o.correcta}
                aria-label={t('revision.marcarCorrecta', { n: i + 1 })}
                onChange={() => setOpciones(opciones.map((x, j) => ({ ...x, correcta: j === i })))}
                className="size-5 accent-[var(--acierto)]"
              />
              <input
                value={o.texto}
                required
                aria-label={t('revision.textoOpcion', { n: i + 1 })}
                onChange={(e) => setOpciones(opciones.map((x, j) => (j === i ? { ...x, texto: e.target.value } : x)))}
                className="h-10 flex-1 rounded-xl border border-borde bg-superficie px-3"
              />
            </div>
          ))}
        </fieldset>
      )}
      <label className="block text-sm font-semibold">
        {t('revision.explicacionCampo')}
        <textarea
          value={explicacion}
          rows={3}
          onChange={(e) => setExplicacion(e.target.value)}
          className="mt-1 block w-full rounded-xl border border-borde bg-superficie p-3 font-normal"
        />
      </label>
      {guardar.isError && (
        <p role="alert" className="text-sm text-fallo">
          {guardar.error.message}
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <Boton type="submit" disabled={guardar.isPending}>
          <Check /> {t('revision.guardarYResolver')}
        </Boton>
        <Boton type="button" variante="fantasma" onClick={cancelar}>
          {t('reporte.cancelar')}
        </Boton>
      </div>
    </form>
  )
}
