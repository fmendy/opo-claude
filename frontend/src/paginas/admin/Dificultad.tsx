import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { RefreshCw, Save } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { Entrada, ErrorOperacion, Guardado } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Rango = components['schemas']['Rango']
type Resultado = components['schemas']['ResultadoRecalculo']

/**
 * Dificultad automática (plan §7.5): rangos de acierto de cada nivel y «Recalcular ahora».
 * El recálculo también se hace solo cada madrugada.
 */
export function AdminDificultad() {
  const { t } = useTranslation()
  const rangos = useQuery({
    queryKey: ['dificultad', 'rangos'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/preguntas/dificultad/rangos')),
  })
  const [resultado, setResultado] = useState<Resultado | null>(null)
  const recalcular = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/admin/preguntas/dificultad/recalcular')),
    onSuccess: setResultado,
  })

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('dificultad.titulo')} />
      <p className="text-sm text-texto-suave">{t('dificultad.explicacion')}</p>

      <Tarjeta className="space-y-3">
        <h2 className="text-lg font-bold">{t('dificultad.recalcular')}</h2>
        <Boton onClick={() => recalcular.mutate()} disabled={recalcular.isPending}>
          <RefreshCw className={recalcular.isPending ? 'animate-spin' : undefined} /> {t('dificultad.recalcularAhora')}
        </Boton>
        <ErrorOperacion error={recalcular.error} />
        {resultado && (
          <div role="status" className="space-y-2 text-sm">
            <p className="font-semibold">
              {t('dificultad.resultado', { evaluadas: resultado.evaluadas, cambiadas: resultado.cambiadas })}
            </p>
            <p className="text-texto-suave">{t('dificultad.sinDatos', { count: resultado.sinDatos, minimo: resultado.minimoRespuestas })}</p>
            <ul className="flex flex-wrap gap-x-4 gap-y-1">
              {Object.entries(resultado.porNivel ?? {}).map(([nivel, n]) => (
                <li key={nivel}>
                  {t(`dificultad.niveles.${nivel}`)}: <strong>{n}</strong>
                </li>
              ))}
            </ul>
          </div>
        )}
      </Tarjeta>

      <Tarjeta>
        {rangos.isPending ? (
          <p aria-busy="true">{t('comun.cargando')}</p>
        ) : rangos.isError ? (
          <ErrorOperacion error={rangos.error} />
        ) : (
          <EditorRangos key={JSON.stringify(rangos.data)} iniciales={rangos.data} />
        )}
      </Tarjeta>
    </div>
  )
}

function EditorRangos({ iniciales }: { iniciales: Rango[] }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [filas, setFilas] = useState(iniciales.map((r) => ({ ...r, min: String(r.aciertoMinimo), max: String(r.aciertoMaximo) })))
  const [guardado, setGuardado] = useState(false)
  const guardar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.PUT('/api/v1/admin/preguntas/dificultad/rangos', {
          body: {
            rangos: filas.map((f) => ({
              codigo: f.codigo!,
              aciertoMinimo: Number(f.min.replace(',', '.')),
              aciertoMaximo: Number(f.max.replace(',', '.')),
            })),
          },
        }),
      ),
    onSuccess: (r) => {
      setGuardado(true)
      cliente.setQueryData(['dificultad', 'rangos'], r)
    },
  })
  const fijar = (i: number, campo: 'min' | 'max', valor: string) => {
    setGuardado(false)
    setFilas((l) => l.map((f, k) => (k === i ? { ...f, [campo]: valor } : f)))
  }
  return (
    <form
      className="space-y-3"
      onSubmit={(e) => {
        e.preventDefault()
        guardar.mutate()
      }}
    >
      <h2 className="text-lg font-bold">{t('dificultad.rangos')}</h2>
      <p className="text-sm text-texto-suave">{t('dificultad.rangosAyuda')}</p>
      <table className="w-full text-sm">
        <thead>
          <tr className="text-left text-texto-suave">
            <th scope="col" className="py-1 font-semibold">{t('dificultad.nivel')}</th>
            <th scope="col" className="py-1 font-semibold">{t('dificultad.desde')}</th>
            <th scope="col" className="py-1 font-semibold">{t('dificultad.hasta')}</th>
          </tr>
        </thead>
        <tbody>
          {filas.map((f, i) => (
            <tr key={f.codigo} className="border-t border-borde">
              <th scope="row" className="py-2 pr-2 text-left font-semibold">{t(`dificultad.niveles.${f.codigo}`)}</th>
              <td className="py-2 pr-2">
                <Entrada inputMode="decimal" aria-label={t('dificultad.desdeDe', { nivel: t(`dificultad.niveles.${f.codigo}`) })} value={f.min} onChange={(e) => fijar(i, 'min', e.target.value)} className="w-28" />
              </td>
              <td className="py-2">
                <Entrada inputMode="decimal" aria-label={t('dificultad.hastaDe', { nivel: t(`dificultad.niveles.${f.codigo}`) })} value={f.max} onChange={(e) => fijar(i, 'max', e.target.value)} className="w-28" />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <ErrorOperacion error={guardar.error} />
      <div className="flex items-center gap-3">
        <Boton type="submit" disabled={guardar.isPending}>
          <Save /> {t('formulario.guardar')}
        </Boton>
        <Guardado visible={guardado} />
      </div>
    </form>
  )
}
