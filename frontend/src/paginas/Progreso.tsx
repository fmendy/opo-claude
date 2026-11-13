import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Award, Lock } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Barra, TarjetaRacha } from '@/componentes/Motivacion'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Casilla, Entrada, ErrorOperacion, Guardado } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { formatear } from '@/lib/formato'
import { CLAVE_PROGRESO, type Medalla, type Progreso as DatosProgreso, useProgreso } from '@/lib/progreso'
import { cn } from '@/lib/utils'

/** Racha, objetivo diario, medallas y progreso por oposición (plan §9), activable por usuario. */
export function Progreso() {
  const { t } = useTranslation()
  const progreso = useProgreso()
  const datos = progreso.data
  const activa = datos?.preferencias?.activa ?? true

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <h1 className="text-3xl font-extrabold">{t('progreso.titulo')}</h1>
      {progreso.error && <ErrorOperacion error={progreso.error} />}
      {datos && activa && (
        <>
          <TarjetaRacha progreso={datos} />
          <Medallas medallas={datos.medallas ?? []} />
          <Oposiciones progreso={datos} />
        </>
      )}
      {datos && !activa && <p className="text-texto-suave">{t('progreso.desactivada')}</p>}
      {/* La clave fuerza a recrear el formulario con los valores del servidor */}
      {datos && <Preferencias key={`${datos.preferencias?.activa}-${datos.preferencias?.objetivoDiario}`} progreso={datos} />}
    </div>
  )
}

function Medallas({ medallas }: { medallas: Medalla[] }) {
  const { t } = useTranslation()
  const conseguidas = medallas.filter((m) => m.fecha).length
  return (
    <section aria-labelledby="titulo-medallas" className="space-y-3">
      <div className="flex items-baseline justify-between gap-2">
        <h2 id="titulo-medallas" className="text-2xl font-bold">{t('progreso.tituloMedallas')}</h2>
        <span className="text-sm text-texto-suave">{t('progreso.conseguidas', { n: conseguidas, total: medallas.length })}</span>
      </div>
      <ul className="grid gap-3 sm:grid-cols-2">
        {medallas.map((m) => {
          const obtenida = Boolean(m.fecha)
          const nombre = t(`progreso.medallas.${m.codigo}.nombre`)
          return (
            <li key={m.codigo}>
              <Tarjeta className={cn('flex h-full gap-3 p-4 sm:p-4', obtenida ? 'border-acento' : 'opacity-80')}>
                <div className={cn('flex size-11 shrink-0 items-center justify-center rounded-xl', obtenida ? 'bg-acento/15' : 'bg-superficie-2')}>
                  {obtenida ? <Award aria-hidden className="size-6 text-acento" /> : <Lock aria-hidden className="size-5 text-texto-suave" />}
                </div>
                <div className="min-w-0 flex-1 space-y-1">
                  <p className="font-bold">
                    {nombre}
                    {m.nueva && <span className="ml-2 text-xs font-semibold text-acento">{t('progreso.nueva')}</span>}
                  </p>
                  <p className="text-sm text-texto-suave">{t(`progreso.medallas.${m.codigo}.descripcion`)}</p>
                  {obtenida ? (
                    <p className="text-xs text-texto-suave">
                      {t('progreso.conseguidaEl', { fecha: new Date(m.fecha!).toLocaleDateString('es-ES') })}
                    </p>
                  ) : (
                    <div className="space-y-0.5">
                      <Barra valor={m.valor ?? 0} total={m.umbral ?? 1} etiqueta={t('progreso.avanceDe', { nombre })} />
                      <p className="text-xs tabular-nums text-texto-suave">
                        {m.valor} / {m.umbral}
                      </p>
                    </div>
                  )}
                </div>
              </Tarjeta>
            </li>
          )
        })}
      </ul>
    </section>
  )
}

function Oposiciones({ progreso }: { progreso: DatosProgreso }) {
  const { t } = useTranslation()
  const lista = progreso.oposiciones ?? []
  return (
    <section aria-labelledby="titulo-progreso-oposiciones" className="space-y-3">
      <h2 id="titulo-progreso-oposiciones" className="text-2xl font-bold">{t('progreso.tituloOposiciones')}</h2>
      <Tarjeta className="space-y-4">
        <p className="text-sm text-texto-suave">{t('progreso.explicacionOposiciones')}</p>
        {lista.length === 0 ? (
          <p className="text-sm">
            {t('progreso.sinOposiciones')}{' '}
            <Link to="/practicar" className="font-semibold text-marca underline">
              {t('progreso.practicar')}
            </Link>
          </p>
        ) : (
          <ul className="space-y-3">
            {lista.map((o) => (
              <li key={o.oposicionId} className="space-y-1">
                <div className="flex justify-between gap-2 text-sm">
                  <span className="truncate font-semibold">{o.titulo}</span>
                  <span className="shrink-0 tabular-nums">{formatear(o.porcentaje ?? 0)} %</span>
                </div>
                <Barra valor={o.acertadas ?? 0} total={o.total ?? 0} etiqueta={t('progreso.acertadasEn', { nombre: o.titulo })} />
                <p className="text-xs text-texto-suave">{t('progreso.acertadasDe', { acertadas: o.acertadas, total: o.total })}</p>
              </li>
            ))}
          </ul>
        )}
      </Tarjeta>
    </section>
  )
}

function Preferencias({ progreso }: { progreso: DatosProgreso }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [activa, setActiva] = useState(progreso.preferencias?.activa ?? true)
  const [objetivo, setObjetivo] = useState(String(progreso.preferencias?.objetivoDiario ?? 20))
  const guardar = useMutation({
    mutationFn: async () =>
      exigir(await api.PUT('/api/v1/progreso/preferencias', { body: { activa, objetivoDiario: Number(objetivo) } })),
    onSuccess: () => void cliente.invalidateQueries({ queryKey: CLAVE_PROGRESO }),
  })
  return (
    <Tarjeta>
      <form
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault()
          guardar.mutate()
        }}
      >
        <h2 className="text-lg font-bold">{t('progreso.preferencias')}</h2>
        <Casilla etiqueta={t('progreso.activar')} checked={activa} onChange={(e) => setActiva(e.target.checked)} />
        <Campo etiqueta={t('progreso.objetivoDiario')} ayuda={t('progreso.ayudaObjetivo')}>
          <Entrada type="number" min={1} max={500} required value={objetivo} onChange={(e) => setObjetivo(e.target.value)} className="w-32" />
        </Campo>
        <div className="flex items-center gap-3">
          <Boton type="submit" disabled={guardar.isPending}>
            {t('formulario.guardar')}
          </Boton>
          <Guardado visible={guardar.isSuccess} />
        </div>
        <ErrorOperacion error={guardar.error} />
      </form>
    </Tarjeta>
  )
}
