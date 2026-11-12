import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, CheckCircle2, Download, FileUp, Loader2, XCircle } from 'lucide-react'
import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, descargarFichero, exigir, subirFichero } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'

type VistaPrevia = components['schemas']['VistaPrevia']

/** Importación de preguntas por CSV (plan §7.7): plantilla, subir, revisar y confirmar. */
export function Importar() {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const entrada = useRef<HTMLInputElement>(null)
  const [loteId, setLoteId] = useState<number | null>(null)
  const [errorDescarga, setErrorDescarga] = useState<string | null>(null)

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
    mutationFn: (fichero: File) => subirFichero<VistaPrevia>('/api/v1/importaciones', 'fichero', fichero),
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
          accept=".csv,text/csv"
          className="sr-only"
          aria-label={t('importar.elegir')}
          onChange={(e) => {
            const f = e.target.files?.[0]
            if (f) subir.mutate(f)
            e.target.value = ''
          }}
        />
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

      {(historial.data?.length ?? 0) > 0 && (
        <Tarjeta className="space-y-2">
          <h2 className="text-lg font-bold">{t('importar.historial')}</h2>
          <ul className="divide-y divide-borde text-sm">
            {historial.data!.map((l) => (
              <li key={l.id}>
                <button type="button" onClick={() => setLoteId(l.id!)} className="flex w-full flex-wrap items-center gap-2 py-2 text-left hover:text-marca">
                  <span className="font-semibold">{l.nombreFichero}</span>
                  <Etiqueta>{t(`importar.estados.${l.estado}`)}</Etiqueta>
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
                <th className="py-1 pr-3 font-semibold">{t('importar.fila')}</th>
                <th className="py-1 pr-3 font-semibold">{t('importar.columna')}</th>
                <th className="py-1 font-semibold">{t('importar.motivo')}</th>
              </tr>
            </thead>
            <tbody>
              {incidencias.map((i, n) => (
                <tr key={n} className="border-t border-borde align-top">
                  <td className="py-1.5 pr-3 tabular-nums">{i.fila}</td>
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

function Cifra({ valor, texto, clase }: { valor: number; texto: string; clase?: string }) {
  return (
    <div className="rounded-xl bg-superficie-2 p-3">
      <p className={cn('font-titulo text-2xl font-extrabold tabular-nums', clase)}>{valor}</p>
      <p className="text-xs text-texto-suave">{texto}</p>
    </div>
  )
}
