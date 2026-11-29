import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Download, Upload } from 'lucide-react'
import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, descargarFichero, exigir, subirFichero } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { Campo, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { ACCIONES_PREGUNTA, type CambioPreguntaPaquete, enCurso, lineasResumen, nombreExportacion, porAccion, sinCambios } from '@/lib/paquetes'
import { CabeceraAdmin } from './CabeceraAdmin'

type Detalle = components['schemas']['PaqueteDetalle']
type Incidencia = components['schemas']['IncidenciaPaquete']

const fecha = (iso?: string | null) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')

/** Importación de paquetes de contenido con vista previa, historial y exportación. */
export function AdminPaquetes() {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const entrada = useRef<HTMLInputElement>(null)
  const [seleccionado, setSeleccionado] = useState<number>()
  const lista = useQuery({
    queryKey: ['admin', 'paquetes'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/paquetes')),
  })
  const subir = useMutation({
    mutationFn: (fichero: File) => subirFichero<Detalle>('/api/v1/admin/paquetes', 'fichero', fichero),
    onSuccess: (d) => {
      setSeleccionado(d.paquete?.id)
      cliente.setQueryData(['admin', 'paquete', d.paquete?.id], d)
      void cliente.invalidateQueries({ queryKey: ['admin', 'paquetes'] })
    },
  })
  return (
    <div className="mx-auto max-w-4xl space-y-4">
      <CabeceraAdmin titulo={t('adminPaquetes.titulo')} />
      <p className="text-texto-suave">{t('adminPaquetes.intro')}</p>
      <div className="grid gap-4 md:grid-cols-2">
        <Tarjeta className="space-y-3">
          <h2 className="text-lg font-bold">{t('adminPaquetes.importar')}</h2>
          <p className="text-sm text-texto-suave">{t('adminPaquetes.ayudaImportar')}</p>
          <input
            ref={entrada}
            type="file"
            accept=".json,application/json"
            className="sr-only"
            aria-label={t('adminPaquetes.elegir')}
            onChange={(e) => {
              const f = e.target.files?.[0]
              if (f) subir.mutate(f)
              e.target.value = ''
            }}
          />
          <Boton onClick={() => entrada.current?.click()} disabled={subir.isPending}>
            <Upload /> {subir.isPending ? t('adminPaquetes.analizando') : t('adminPaquetes.elegir')}
          </Boton>
          <ErrorOperacion error={subir.error} />
        </Tarjeta>
        <Exportar />
      </div>
      {seleccionado !== undefined && <DetallePaquete id={seleccionado} cerrar={() => setSeleccionado(undefined)} />}
      <Tarjeta className="space-y-3">
        <h2 className="text-lg font-bold">{t('adminPaquetes.historial')}</h2>
        <ErrorOperacion error={lista.error} />
        {lista.data?.length === 0 ? (
          <p className="text-sm text-texto-suave">{t('adminPaquetes.historialVacio')}</p>
        ) : (
          <ul className="divide-y divide-borde">
            {lista.data?.map((p) => (
              <li key={p.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
                <span className="min-w-0">
                  <span className="block truncate font-semibold">{p.nombre}</span>
                  <span className="block text-xs text-texto-suave">
                    {t('adminPaquetes.subidoPor', { fecha: fecha(p.fechaCreacion), nick: p.creadoPor ?? '—' })}
                  </span>
                </span>
                <span className="flex items-center gap-2">
                  <Etiqueta>{t(`adminPaquetes.estados.${p.estado}`)}</Etiqueta>
                  <Boton tamano="sm" variante="secundario" onClick={() => setSeleccionado(p.id)} aria-label={t('adminPaquetes.verPaquete', { nombre: p.nombre })}>
                    {t('adminPaquetes.ver')}
                  </Boton>
                </span>
              </li>
            ))}
          </ul>
        )}
      </Tarjeta>
    </div>
  )
}

function Exportar() {
  const { t } = useTranslation()
  const [oposicion, setOposicion] = useState('')
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })).contenido ?? [],
  })
  const exportar = useMutation({
    mutationFn: () =>
      descargarFichero(
        `/api/v1/admin/paquetes/exportar${oposicion ? `?oposicionId=${oposicion}` : ''}`,
        nombreExportacion(oposicion ? `oposicion-${oposicion}` : undefined),
      ),
  })
  return (
    <Tarjeta className="space-y-3">
      <h2 className="text-lg font-bold">{t('adminPaquetes.exportar')}</h2>
      <p className="text-sm text-texto-suave">{t('adminPaquetes.ayudaExportar')}</p>
      <Campo etiqueta={t('adminPaquetes.oposicion')}>
        <Selector value={oposicion} onChange={(e) => setOposicion(e.target.value)}>
          <option value="">{t('adminPaquetes.todoElContenido')}</option>
          {oposiciones.data?.map((o) => (
            <option key={o.id} value={o.id}>
              {o.titulo}
            </option>
          ))}
        </Selector>
      </Campo>
      <Boton variante="secundario" onClick={() => exportar.mutate()} disabled={exportar.isPending}>
        <Download /> {t('adminPaquetes.descargar')}
      </Boton>
      <ErrorOperacion error={exportar.error} />
    </Tarjeta>
  )
}

function DetallePaquete({ id, cerrar }: { id: number; cerrar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [confirmar, setConfirmar] = useState(false)
  const detalle = useQuery({
    queryKey: ['admin', 'paquete', id],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/paquetes/{id}', { params: { path: { id } } })),
    refetchInterval: (q) => (enCurso(q.state.data?.paquete?.estado) ? 2000 : false),
  })
  const actualizar = (d: Detalle) => {
    cliente.setQueryData(['admin', 'paquete', id], d)
    void cliente.invalidateQueries({ queryKey: ['admin', 'paquetes'] })
    setConfirmar(false)
  }
  const aplicar = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/admin/paquetes/{id}/aplicar', { params: { path: { id } } })),
    onSuccess: actualizar,
  })
  const descartar = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/admin/paquetes/{id}/descartar', { params: { path: { id } } })),
    onSuccess: actualizar,
  })
  const d = detalle.data
  if (!d) return <ErrorOperacion error={detalle.error} />
  const paquete = d.paquete
  const resumen = d.diferencias?.resumen
  const analizado = paquete?.estado === 'ANALIZADO'
  return (
    <Tarjeta className="space-y-4" aria-labelledby="titulo-paquete">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h2 id="titulo-paquete" className="text-xl font-bold">{paquete?.nombre}</h2>
          <p className="text-sm text-texto-suave">
            {t('adminPaquetes.subidoPor', { fecha: fecha(paquete?.fechaCreacion), nick: paquete?.creadoPor ?? '—' })}
            {paquete?.aplicadoPor && (
              <>
                {' · '}
                {t(paquete.estado === 'DESCARTADO' ? 'adminPaquetes.descartadoPor' : 'adminPaquetes.aplicadoPor', {
                  fecha: fecha(paquete.fechaAplicacion),
                  nick: paquete.aplicadoPor,
                })}
              </>
            )}
          </p>
        </div>
        <span className="flex items-center gap-2">
          <Etiqueta>{t(`adminPaquetes.estados.${paquete?.estado}`)}</Etiqueta>
          <Boton tamano="sm" variante="fantasma" onClick={cerrar}>
            {t('adminPaquetes.cerrar')}
          </Boton>
        </span>
      </div>

      {d.resultado && <Resultado resultado={d.resultado} />}

      <section aria-labelledby="titulo-vista" className="space-y-3">
        <h3 id="titulo-vista" className="font-bold">
          {analizado || enCurso(paquete?.estado) ? t('adminPaquetes.vistaPrevia') : t('adminPaquetes.vistaPreviaAlSubir')}
        </h3>
        {sinCambios(resumen) ? (
          <p className="rounded-xl bg-acierto-suave p-3 text-sm">{t('adminPaquetes.sinCambios', { count: resumen?.preguntasSinCambios ?? 0 })}</p>
        ) : (
          <ul className="flex flex-wrap gap-2" aria-label={t('adminPaquetes.resumen')}>
            {lineasResumen(resumen).map((l) => (
              <li key={l.clave}>
                <Etiqueta className={l.clave === 'errores' ? 'bg-fallo-suave text-fallo' : undefined}>
                  {t(`adminPaquetes.recuentos.${l.clave}`, { count: l.valor })}
                </Etiqueta>
              </li>
            ))}
          </ul>
        )}
        <Incidencias titulo={t('adminPaquetes.errores')} lista={d.diferencias?.errores} peligro />
        <Incidencias titulo={t('adminPaquetes.avisos')} lista={d.diferencias?.avisos} />
        <ListaNombres titulo={t('adminPaquetes.oposicionesNuevas')} nombres={d.diferencias?.oposicionesNuevas} />
        <ListaNombres titulo={t('adminPaquetes.convocatoriasNuevas')} nombres={d.diferencias?.convocatoriasNuevas} />
        <ListaNombres titulo={t('adminPaquetes.convocatoriasModificadas')} nombres={d.diferencias?.convocatoriasModificadas} />
        <ListaNombres titulo={t('adminPaquetes.normasNuevas')} nombres={d.diferencias?.normasNuevas} />
        <ListaNombres titulo={t('adminPaquetes.categoriasNuevas')} nombres={d.diferencias?.categoriasNuevas} />
        <ListaNombres titulo={t('adminPaquetes.examenesNuevos')} nombres={d.diferencias?.examenesNuevos} />
        <ListaNombres titulo={t('adminPaquetes.plantillasNuevas')} nombres={d.diferencias?.plantillasNuevas} />
        <PreguntasPorAccion preguntas={d.diferencias?.preguntas} />
      </section>

      {analizado && (
        <div className="flex flex-wrap gap-2 border-t border-borde pt-3">
          {confirmar ? (
            <>
              <Boton onClick={() => aplicar.mutate()} disabled={aplicar.isPending}>
                {t('adminPaquetes.confirmarAplicar')}
              </Boton>
              <Boton variante="secundario" onClick={() => setConfirmar(false)}>
                {t('adminPaquetes.cancelar')}
              </Boton>
            </>
          ) : (
            <Boton onClick={() => setConfirmar(true)}>{t('adminPaquetes.aplicar')}</Boton>
          )}
          <Boton variante="secundario" onClick={() => descartar.mutate()} disabled={descartar.isPending}>
            {t('adminPaquetes.descartar')}
          </Boton>
        </div>
      )}
      {enCurso(paquete?.estado) && <p aria-live="polite" className="text-sm font-semibold">{t('adminPaquetes.aplicando')}</p>}
      <ErrorOperacion error={aplicar.error ?? descartar.error} />
    </Tarjeta>
  )
}

function Resultado({ resultado: r }: { resultado: NonNullable<Detalle['resultado']> }) {
  const { t } = useTranslation()
  return (
    <section aria-labelledby="titulo-resultado" className="space-y-2 rounded-xl border border-borde p-3">
      <h3 id="titulo-resultado" className="font-bold">{t('adminPaquetes.resultado')}</h3>
      {r.error ? (
        <p className="text-sm text-fallo">{r.error}</p>
      ) : (
        <p className="text-sm">{t('adminPaquetes.resultadoTexto', { creados: r.creados ?? 0, actualizadas: r.actualizadas ?? 0 })}</p>
      )}
      <Incidencias titulo={t('adminPaquetes.erroresAlAplicar')} lista={r.errores} peligro />
    </section>
  )
}

function Incidencias({ titulo, lista, peligro = false }: { titulo: string; lista?: Incidencia[]; peligro?: boolean }) {
  if (!lista?.length) return null
  return (
    <details open={peligro} className={peligro ? 'rounded-xl bg-fallo-suave p-3' : 'rounded-xl bg-superficie-2 p-3'}>
      <summary className="cursor-pointer font-semibold">
        {titulo} ({lista.length})
      </summary>
      <ul className="mt-2 space-y-1 text-sm">
        {lista.map((i, n) => (
          <li key={n}>
            <span className="font-semibold">{i.elemento}:</span> {i.mensaje}
          </li>
        ))}
      </ul>
    </details>
  )
}

function ListaNombres({ titulo, nombres }: { titulo: string; nombres?: string[] }) {
  if (!nombres?.length) return null
  return (
    <details className="rounded-xl bg-superficie-2 p-3">
      <summary className="cursor-pointer font-semibold">
        {titulo} ({nombres.length})
      </summary>
      <ul className="mt-2 list-disc space-y-1 pl-5 text-sm">
        {nombres.map((n) => (
          <li key={n}>{n}</li>
        ))}
      </ul>
    </details>
  )
}

const POR_PAGINA = 50

function PreguntasPorAccion({ preguntas }: { preguntas?: CambioPreguntaPaquete[] }) {
  const { t } = useTranslation()
  const grupos = porAccion(preguntas)
  return (
    <>
      {ACCIONES_PREGUNTA.map((accion) => {
        const lista = grupos.get(accion) ?? []
        return lista.length === 0 ? null : <GrupoPreguntas key={accion} titulo={t(`adminPaquetes.acciones.${accion}`, { count: lista.length })} lista={lista} abierto={accion === 'MODIFICADA'} />
      })}
    </>
  )
}

function GrupoPreguntas({ titulo, lista, abierto }: { titulo: string; lista: CambioPreguntaPaquete[]; abierto: boolean }) {
  const { t } = useTranslation()
  const [visibles, setVisibles] = useState(POR_PAGINA)
  return (
    <details open={abierto} className="rounded-xl border border-borde p-3">
      <summary className="cursor-pointer font-semibold">{titulo}</summary>
      <ul className="mt-2 space-y-3">
        {lista.slice(0, visibles).map((p) => (
          <li key={p.clave} className="space-y-1">
            <p className="text-sm">
              <span className="font-mono text-xs text-texto-suave">{p.clave}</span>{' '}
              <span className="font-semibold">{p.enunciado}</span>
            </p>
            {p.motivo && <p className="text-sm text-texto-suave">{p.motivo}</p>}
            {(p.campos?.length ?? 0) > 0 && (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <caption className="sr-only">{t('adminPaquetes.cambiosDe', { clave: p.clave })}</caption>
                  <thead>
                    <tr className="text-texto-suave">
                      <th scope="col" className="w-32 py-1 pr-2 font-semibold">{t('adminPaquetes.campo')}</th>
                      <th scope="col" className="py-1 pr-2 font-semibold">{t('adminPaquetes.antes')}</th>
                      <th scope="col" className="py-1 font-semibold">{t('adminPaquetes.despues')}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {p.campos?.map((c) => (
                      <tr key={c.campo} className="border-t border-borde align-top">
                        <th scope="row" className="py-1 pr-2 font-semibold">{c.campo}</th>
                        <td className="whitespace-pre-wrap py-1 pr-2 text-fallo">{c.antes || '—'}</td>
                        <td className="whitespace-pre-wrap py-1 text-acierto">{c.despues || '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </li>
        ))}
      </ul>
      {lista.length > visibles && (
        <Boton tamano="sm" variante="secundario" className="mt-2" onClick={() => setVisibles((v) => v + POR_PAGINA)}>
          {t('adminPaquetes.mostrarMas', { count: lista.length - visibles })}
        </Boton>
      )}
    </details>
  )
}
