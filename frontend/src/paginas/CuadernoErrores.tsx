import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, CheckCircle2, NotebookPen, Shuffle } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { anotarMotivo, MOTIVOS_FALLO, type MotivoFallo } from '@/lib/cuaderno'
import { cn } from '@/lib/utils'

type Filtro = MotivoFallo | 'SIN' | null

/**
 * Cuaderno de errores: cuántos fallos hay de cada motivo (con un consejo según el que más pesa) y las
 * preguntas falladas, para cambiar su motivo o hacer un examen con ellas.
 */
export function CuadernoErrores() {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [parametros] = useSearchParams()
  const deUrl = parametros.get('motivo')
  const [filtro, setFiltro] = useState<Filtro>(deUrl === 'SIN' || MOTIVOS_FALLO.includes(deUrl as MotivoFallo) ? (deUrl as Filtro) : null)
  const cuaderno = useQuery({
    queryKey: ['cuaderno-errores', filtro],
    queryFn: async () => exigir(await api.GET('/api/v1/cuaderno-errores', { params: { query: { motivo: filtro ?? undefined } } })),
  })
  const cambiar = useMutation({
    mutationFn: async ({ preguntaId, motivo }: { preguntaId: number; motivo: MotivoFallo | '' }) => {
      if (motivo) return anotarMotivo(preguntaId, motivo)
      const r = await api.DELETE('/api/v1/preguntas/{id}/motivo-fallo', { params: { path: { id: preguntaId } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => void cliente.invalidateQueries({ queryKey: ['cuaderno-errores'] }),
  })
  const c = cuaderno.data
  const porMotivo = (c?.porMotivo ?? {}) as Partial<Record<MotivoFallo, number>>
  const clasificadas = MOTIVOS_FALLO.reduce((n, m) => n + (porMotivo[m] ?? 0), 0)
  const principal = clasificadas >= 5 ? MOTIVOS_FALLO.reduce((a, b) => ((porMotivo[b] ?? 0) > (porMotivo[a] ?? 0) ? b : a)) : null
  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <Link to="/repaso" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft className="size-4" /> {t('repaso.titulo')}
      </Link>
      <div>
        <h1 className="flex items-center gap-2 text-3xl font-extrabold">
          <NotebookPen aria-hidden className="size-7 text-marca" /> {t('cuaderno.titulo')}
        </h1>
        <p className="text-texto-suave">{t('cuaderno.subtitulo')}</p>
      </div>

      {c && (
        <Tarjeta className="space-y-3">
          <ul className="space-y-2">
            {MOTIVOS_FALLO.map((m) => {
              const n = porMotivo[m] ?? 0
              return (
                <li key={m} className="grid grid-cols-[10rem_1fr_2.5rem] items-center gap-2 text-sm">
                  <span>{t(`cuaderno.motivos.${m}`)}</span>
                  <span aria-hidden className="h-3 overflow-hidden rounded-full bg-superficie-2">
                    <span className="block h-full rounded-full bg-marca" style={{ width: `${clasificadas ? (n / clasificadas) * 100 : 0}%` }} />
                  </span>
                  <span className="text-right font-semibold">{n}</span>
                </li>
              )
            })}
            <li className="grid grid-cols-[10rem_1fr_2.5rem] items-center gap-2 text-sm text-texto-suave">
              <span>{t('cuaderno.motivos.SIN')}</span>
              <span />
              <span className="text-right font-semibold">{c.sinClasificar}</span>
            </li>
          </ul>
          {principal && <p className="rounded-xl bg-marca-suave px-3 py-2 text-sm">{t(`cuaderno.consejo.${principal}`)}</p>}
          <Boton variante="secundario" tamano="sm" comoHijo>
            <Link to="/examenes/crear?origen=FALLADAS">
              <Shuffle /> {t('cuaderno.examen')}
            </Link>
          </Boton>
        </Tarjeta>
      )}

      <div role="group" aria-label={t('cuaderno.titulo')} className="flex flex-wrap gap-2">
        {([null, ...MOTIVOS_FALLO, 'SIN'] as Filtro[]).map((f) => (
          <button
            key={f ?? 'TODAS'}
            type="button"
            aria-pressed={filtro === f}
            onClick={() => setFiltro(f)}
            className={cn('rounded-full border px-3 py-1 text-sm font-semibold', filtro === f ? 'border-marca bg-marca-suave' : 'border-borde text-texto-suave')}
          >
            {f ? t(`cuaderno.motivos.${f}`) : t('cuaderno.todas')}
          </button>
        ))}
      </div>

      <ErrorOperacion error={cuaderno.error ?? cambiar.error} />
      {c && c.preguntas?.length === 0 && <Tarjeta className="text-texto-suave">{t('cuaderno.vacio')}</Tarjeta>}
      <ol className="space-y-3">
        {c?.preguntas?.map((e) => (
          <li key={e.preguntaId}>
            <Tarjeta className="space-y-2 p-4 sm:p-4">
              <p className="whitespace-pre-line font-semibold">{e.enunciado}</p>
              <div className="flex flex-wrap items-center gap-2 text-xs text-texto-suave">
                <span>{t('cuaderno.fallos', { count: e.fallos })}</span>
                {e.ultimoFallo && <span>· {new Date(e.ultimoFallo).toLocaleDateString('es-ES')}</span>}
                {e.ultimaAcertada && (
                  <Etiqueta className="gap-1 bg-acierto-suave">
                    <CheckCircle2 aria-hidden className="size-3.5 text-acierto" /> {t('cuaderno.yaLaSabes')}
                  </Etiqueta>
                )}
                <label className="ml-auto inline-flex items-center gap-1">
                  <span className="sr-only">{t('cuaderno.porQue')}</span>
                  <select
                    value={e.motivo ?? ''}
                    disabled={cambiar.isPending}
                    onChange={(ev) => cambiar.mutate({ preguntaId: e.preguntaId!, motivo: ev.target.value as MotivoFallo | '' })}
                    className="h-8 rounded-lg border border-borde bg-superficie px-2 text-xs text-texto"
                  >
                    <option value="">{t('cuaderno.motivos.SIN')}</option>
                    {MOTIVOS_FALLO.map((m) => (
                      <option key={m} value={m}>
                        {t(`cuaderno.motivos.${m}`)}
                      </option>
                    ))}
                  </select>
                </label>
              </div>
            </Tarjeta>
          </li>
        ))}
      </ol>
    </div>
  )
}
