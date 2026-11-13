import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, CheckCircle2, Download, FileUp, Loader2, XCircle } from 'lucide-react'
import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, descargarFichero, exigir, subirFichero } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { tieneRol, useSesion } from '@/auth/sesion'
import { SelectorTemas, type TemaElegido } from '@/componentes/editor/SelectorTemas'
import { ListaSeleccion } from '@/componentes/ListaSeleccion'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Casilla, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'

type VistaPrevia = components['schemas']['VistaPrevia']

const FORMATOS = ['CSV', 'EXCEL', 'AIKEN', 'GIFT'] as const
const NOMBRES_EXPORTACION: Record<(typeof FORMATOS)[number], string> = {
  CSV: 'preguntas.csv',
  EXCEL: 'preguntas.xlsx',
  AIKEN: 'preguntas-aiken.txt',
  GIFT: 'preguntas.gift',
}

/**
 * Importación de preguntas desde CSV, Excel, Aiken o GIFT (plan §7.5 y §7.7): plantilla,
 * subir, revisar y confirmar. Y exportación en los mismos formatos.
 */
export function Importar() {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const entrada = useRef<HTMLInputElement>(null)
  const [loteId, setLoteId] = useState<number | null>(null)
  const [errorDescarga, setErrorDescarga] = useState<string | null>(null)
  const [formato, setFormato] = useState('')
  const [temas, setTemas] = useState<TemaElegido[]>([])
  const [categoriaIds, setCategoriaIds] = useState<number[]>([])
  const categorias = useQuery({ queryKey: ['categorias'], queryFn: async () => exigir(await api.GET('/api/v1/categorias')) })

  const historial = useQuery({
    queryKey: ['importaciones'],
    queryFn: async () => exigir(await api.GET('/api/v1/importaciones')),
  })

  const lote = useQuery({
    queryKey: ['importaciones', loteId],
    enabled: loteId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/importaciones/{id}', { params: { path: { id: loteId! } } })),
    // Mientras se importa en el servidor, se consulta cada segundo
    refetchInterval: (q) => (q.state.data?.lote?.estado === 'IMPORTANDO' ? 1000 : false),
  })

  const subir = useMutation({
    mutationFn: (fichero: File) =>
      subirFichero<VistaPrevia>('/api/v1/importaciones', 'fichero', fichero, {
        formato,
        temaIds: temas.map((x) => x.id),
        categoriaIds,
      }),
    onSuccess: (v) => {
      cliente.setQueryData(['importaciones', v.lote!.id], v)
      setLoteId(v.lote!.id!)
      void cliente.invalidateQueries({ queryKey: ['importaciones'], exact: true })
    },
  })

  const confirmar = useMutation({
    mutationFn: async (id: number) =>
      exigir(await api.POST('/api/v1/importaciones/{id}/confirmar', { params: { path: { id } } })),
    onSuccess: (v) => {
      cliente.setQueryData(['importaciones', v.lote!.id], v)
      void cliente.invalidateQueries({ queryKey: ['importaciones'], exact: true })
    },
  })

  async function descargar(ruta: string, nombre: string) {
    setErrorDescarga(null)
    try {
      await descargarFichero(ruta, nombre)
    } catch (e) {
      setErrorDescarga(e instanceof Error ? e.message : String(e))
    }
  }

  const vista = lote.data
  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <h1 className="text-3xl font-extrabold">{t('importar.titulo')}</h1>

      <Tarjeta className="space-y-4">
        <ol className="list-decimal space-y-1 pl-5 text-sm text-texto-suave">
          <li>{t('importar.paso1')}</li>
          <li>{t('importar.paso2')}</li>
          <li>{t('importar.paso3')}</li>
        </ol>
        <div className="flex flex-wrap gap-2">
          <Boton variante="secundario" tamano="sm" onClick={() => void descargar('/api/v1/importaciones/plantilla-csv', 'plantilla-preguntas.csv')}>
            <Download /> {t('importar.plantilla')}
          </Boton>
          <Boton variante="secundario" tamano="sm" onClick={() => void descargar('/api/v1/importaciones/referencias-csv', 'referencias.csv')}>
            <Download /> {t('importar.referencias')}
          </Boton>
        </div>
        <input
          ref={entrada}
          type="file"
          accept=".csv,.xlsx,.txt,.gift,text/csv"
          className="sr-only"
          aria-label={t('importar.elegir')}
          onChange={(e) => {
            const f = e.target.files?.[0]
            if (f) subir.mutate(f)
            e.target.value = ''
          }}
        />
        <div className="space-y-3 rounded-xl border border-borde p-3">
          <Campo etiqueta={t('importar.formato')} ayuda={t('importar.ayudaFormato')}>
            <Selector value={formato} onChange={(e) => setFormato(e.target.value)}>
              <option value="">{t('importar.formatoAutomatico')}</option>
              {FORMATOS.map((f) => (
                <option key={f} value={f}>
                  {t(`importar.formatos.${f}`)}
                </option>
              ))}
            </Selector>
          </Campo>
          <div className="space-y-1">
            <p className="text-sm font-semibold">{t('importar.comunes')}</p>
            <p className="text-xs text-texto-suave">{t('importar.ayudaComunes')}</p>
          </div>
          <SelectorTemas seleccionados={temas} cambiar={setTemas} />
          <ListaSeleccion
            titulo={t('editor.categorias')}
            elementos={(categorias.data ?? []).map((c) => ({ id: c.id!, nombre: c.nombre! }))}
            elegidos={categoriaIds}
            cambiar={setCategoriaIds}
          />
        </div>
        <Boton onClick={() => entrada.current?.click()} disabled={subir.isPending}>
          {subir.isPending ? <Loader2 className="animate-spin" /> : <FileUp />} {subir.isPending ? t('importar.validando') : t('importar.elegir')}
        </Boton>
        <p className="text-xs text-texto-suave">{t('importar.limites')}</p>
        {(subir.isError || errorDescarga) && (
          <p role="alert" className="text-sm text-fallo">
            {subir.error?.message ?? errorDescarga}
          </p>
        )}
      </Tarjeta>

      {vista?.lote && (
        <ResultadoLote
          vista={vista}
          confirmando={confirmar.isPending}
          errorConfirmar={confirmar.error?.message}
          confirmar={() => confirmar.mutate(vista.lote!.id!)}
          descargarErrores={() =>
            void descargar(`/api/v1/importaciones/${vista.lote!.id}/errores.csv`, `errores-importacion-${vista.lote!.id}.csv`)
          }
        />
      )}

      <Exportar alError={setErrorDescarga} />

      {(historial.data?.length ?? 0) > 0 && (
        <Tarjeta className="space-y-2">
          <h2 className="text-lg font-bold">{t('importar.historial')}</h2>
          <ul className="divide-y divide-borde text-sm">
            {historial.data!.map((l) => (
              <li key={l.id}>
                <button type="button" onClick={() => setLoteId(l.id!)} className="flex w-full flex-wrap items-center gap-2 py-2 text-left hover:text-marca">
                  <span className="font-semibold">{l.nombreFichero}</span>
                  <Etiqueta>{t(`importar.estados.${l.estado}`)}</Etiqueta>
                  {l.formato !== 'CSV' && <Etiqueta>{t(`importar.formatos.${l.formato}`)}</Etiqueta>}
                  <span className="text-texto-suave">
                    {t('importar.resumenCorto', { importadas: l.filasImportadas, totales: l.filasTotales })} ·{' '}
                    {new Date(l.fecha!).toLocaleString('es-ES', { dateStyle: 'short', timeStyle: 'short' })}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </Tarjeta>
      )}
    </div>
  )
}

function ResultadoLote({
  vista,
  confirmando,
  errorConfirmar,
  confirmar,
  descargarErrores,
}: {
  vista: VistaPrevia
  confirmando: boolean
  errorConfirmar?: string
  confirmar: () => void
  descargarErrores: () => void
}) {
  const { t } = useTranslation()
  const l = vista.lote!
  const incidencias = vista.incidencias ?? []
  const estado = l.estado
  // En Aiken y GIFT no hay filas: se cuenta por preguntas (la fila 2 es la pregunta 1)
  const porPreguntas = l.formato === 'AIKEN' || l.formato === 'GIFT'

  return (
    <Tarjeta className="space-y-4" aria-live="polite">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-bold">{l.nombreFichero}</h2>
        <Etiqueta>{t(`importar.estados.${estado}`)}</Etiqueta>
      </div>

      <div className="grid grid-cols-3 gap-3 text-center">
        <Cifra valor={l.filasTotales!} texto={t('importar.filas')} />
        <Cifra valor={estado === 'IMPORTADA' ? l.filasImportadas! : l.filasCorrectas!} texto={estado === 'IMPORTADA' ? t('importar.importadas') : t('importar.validas')} clase="text-acierto" />
        <Cifra valor={l.filasErroneas!} texto={t('importar.rechazadas')} clase={l.filasErroneas ? 'text-fallo' : undefined} />
      </div>

      {estado === 'IMPORTANDO' && (
        <p className="flex items-center gap-2 font-semibold text-marca">
          <Loader2 className="size-5 animate-spin" /> {t('importar.importando', { n: l.filasCorrectas })}
        </p>
      )}
      {estado === 'IMPORTADA' && (
        <p className="flex items-center gap-2 font-semibold text-acierto">
          <CheckCircle2 className="size-5" /> {t('importar.terminada', { count: l.filasImportadas })}
        </p>
      )}

      {incidencias.length > 0 && (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="text-texto-suave">
              <tr>
                <th className="py-1 pr-3 font-semibold">{porPreguntas ? t('importar.pregunta') : t('importar.fila')}</th>
                <th className="py-1 pr-3 font-semibold">{t('importar.columna')}</th>
                <th className="py-1 font-semibold">{t('importar.motivo')}</th>
              </tr>
            </thead>
            <tbody>
              {incidencias.map((i, n) => (
                <tr key={n} className="border-t border-borde align-top">
                  <td className="py-1.5 pr-3 tabular-nums">{porPreguntas ? i.fila! - 1 : i.fila}</td>
                  <td className="py-1.5 pr-3 font-mono text-xs">{i.columna ?? '—'}</td>
                  <td className={cn('flex gap-1.5 py-1.5', i.bloqueante ? 'text-fallo' : 'text-texto')}>
                    {i.bloqueante ? (
                      <XCircle aria-label={t('importar.error')} className="mt-0.5 size-4 shrink-0" />
                    ) : (
                      <AlertTriangle aria-label={t('importar.aviso')} className="mt-0.5 size-4 shrink-0 text-acento" />
                    )}
                    <span>{i.mensaje}</span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {(vista.incidenciasOmitidas ?? 0) > 0 && (
            <p className="mt-2 text-xs text-texto-suave">{t('importar.omitidas', { n: vista.incidenciasOmitidas })}</p>
          )}
        </div>
      )}

      {errorConfirmar && (
        <p role="alert" className="text-sm text-fallo">
          {errorConfirmar}
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        {estado === 'VALIDADA' && (
          <Boton onClick={confirmar} disabled={confirmando || !l.filasCorrectas}>
            <CheckCircle2 /> {t('importar.confirmar', { count: l.filasCorrectas })}
          </Boton>
        )}
        {(l.filasErroneas ?? 0) > 0 && (
          <Boton variante="secundario" onClick={descargarErrores}>
            <Download /> {t('importar.descargarErrores')}
          </Boton>
        )}
      </div>
    </Tarjeta>
  )
}

/** Exporta las preguntas propias (o todas, un administrador) en cualquiera de los formatos. */
function Exportar({ alError }: { alError: (e: string | null) => void }) {
  const { t } = useTranslation()
  const admin = tieneRol(useSesion((s) => s.usuario), 'ADMINISTRADOR')
  const [formato, setFormato] = useState<(typeof FORMATOS)[number]>('CSV')
  const [todas, setTodas] = useState(false)
  const [descargando, setDescargando] = useState(false)

  async function exportar() {
    alError(null)
    setDescargando(true)
    try {
      await descargarFichero(`/api/v1/importaciones/exportar?formato=${formato}&todas=${admin && todas}`, NOMBRES_EXPORTACION[formato])
    } catch (e) {
      alError(e instanceof Error ? e.message : String(e))
    } finally {
      setDescargando(false)
    }
  }

  return (
    <Tarjeta className="space-y-3">
      <h2 className="text-lg font-bold">{t('importar.exportarTitulo')}</h2>
      <p className="text-sm text-texto-suave">{t('importar.exportarTexto')}</p>
      <div className="flex flex-wrap items-end gap-3">
        <Campo etiqueta={t('importar.formatoExportacion')}>
          <Selector value={formato} onChange={(e) => setFormato(e.target.value as (typeof FORMATOS)[number])}>
            {FORMATOS.map((f) => (
              <option key={f} value={f}>
                {t(`importar.formatos.${f}`)}
              </option>
            ))}
          </Selector>
        </Campo>
        {admin && <Casilla etiqueta={t('importar.exportarTodas')} checked={todas} onChange={(e) => setTodas(e.target.checked)} />}
        <Boton variante="secundario" onClick={() => void exportar()} disabled={descargando}>
          {descargando ? <Loader2 className="animate-spin" /> : <Download />} {t('importar.exportar')}
        </Boton>
      </div>
      {formato === 'AIKEN' && <p className="text-xs text-texto-suave">{t('importar.notaAiken')}</p>}
    </Tarjeta>
  )
}

function Cifra({ valor, texto, clase }: { valor: number; texto: string; clase?: string }) {
  return (
    <div className="rounded-xl bg-superficie-2 p-3">
      <p className={cn('font-titulo text-2xl font-extrabold tabular-nums', clase)}>{valor}</p>
      <p className="text-xs text-texto-suave">{texto}</p>
    </div>
  )
}
