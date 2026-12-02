import { useQueryClient } from '@tanstack/react-query'
import { BarChart3, BookOpenCheck, CalendarCheck, Check, ChevronLeft, ChevronRight, Repeat, Shuffle, Timer, type LucideIcon } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ElegirMisOposiciones } from '@/componentes/MisOposiciones'
import { NuevoPlan } from '@/componentes/NuevoPlan'
import { Boton } from '@/componentes/ui/boton'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { pasoActual, PRIMERAS_PREGUNTAS, type DatosPasos, type Paso } from '@/lib/primerosPasos'
import { cn } from '@/lib/utils'

const PASOS: Paso[] = ['oposicion', 'plan', 'preguntas', 'visita']

/** Diapositivas de la visita rápida: qué hay en cada parte de la aplicación. */
const VISITA: { clave: string; icono: LucideIcon; enlace: string }[] = [
  { clave: 'practicar', icono: Shuffle, enlace: '/practicar' },
  { clave: 'repaso', icono: Repeat, enlace: '/repaso' },
  { clave: 'examenes', icono: BookOpenCheck, enlace: '/examenes' },
  { clave: 'plan', icono: CalendarCheck, enlace: '/plan' },
  { clave: 'estudio', icono: Timer, enlace: '/estudio' },
  { clave: 'estadisticas', icono: BarChart3, enlace: '/estadisticas' },
]

/**
 * Primeros pasos de un usuario nuevo: elegir su oposición, crear el plan hasta el examen (o dejarlo para
 * más tarde), responder sus primeras preguntas y una visita rápida a la aplicación. Se puede saltar.
 */
export function PrimerosPasos({
  datos,
  sinPlan,
  saltarPlan,
  terminar,
}: {
  datos: DatosPasos
  sinPlan: boolean
  saltarPlan: () => void
  terminar: () => void
}) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const actual = pasoActual(datos, sinPlan)
  const indice = PASOS.indexOf(actual)
  return (
    <Tarjeta className="space-y-4 border-2 border-marca">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h2 className="text-xl font-bold">{t('primerosPasos.titulo')}</h2>
          <p className="text-sm text-texto-suave">{t('primerosPasos.subtitulo')}</p>
        </div>
        <Boton variante="fantasma" tamano="sm" onClick={terminar}>
          {t('primerosPasos.saltar')}
        </Boton>
      </div>
      <ol className="flex flex-wrap gap-2" aria-label={t('primerosPasos.titulo')}>
        {PASOS.map((p, i) => (
          <li
            key={p}
            aria-current={p === actual ? 'step' : undefined}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold',
              i < indice ? 'bg-acierto-suave' : p === actual ? 'bg-marca text-marca-contraste' : 'bg-superficie-2 text-texto-suave',
            )}
          >
            {i < indice ? <Check aria-hidden className="size-3.5" /> : <span aria-hidden>{i + 1}</span>}
            {i < indice && <span className="sr-only">{t('hoy.hecho')}: </span>}
            {t(`primerosPasos.pasos.${p}`)}
          </li>
        ))}
      </ol>

      {actual === 'oposicion' && (
        <div className="space-y-2">
          <p className="font-semibold">{t('misOposiciones.pregunta')}</p>
          <p className="text-sm text-texto-suave">{t('misOposiciones.explicacion')}</p>
          <ElegirMisOposiciones alGuardar={() => void cliente.invalidateQueries({ queryKey: ['mis-oposiciones'] })} />
        </div>
      )}
      {actual === 'plan' && (
        <div className="space-y-2">
          <p className="text-sm text-texto-suave">{t('primerosPasos.planAyuda')}</p>
          <NuevoPlan alCrear={() => void cliente.invalidateQueries({ queryKey: ['planes-estudio'] })} />
          <Boton variante="fantasma" tamano="sm" onClick={saltarPlan}>
            {t('primerosPasos.planDespues')}
          </Boton>
        </div>
      )}
      {actual === 'preguntas' && (
        <div className="space-y-3">
          <p className="text-sm">{t('primerosPasos.preguntasAyuda', { count: PRIMERAS_PREGUNTAS, hechas: datos.respuestas })}</p>
          <Boton comoHijo>
            <Link to={`/practicar?bloque=${PRIMERAS_PREGUNTAS}`}>
              <Shuffle /> {t('primerosPasos.empezarPreguntas', { count: PRIMERAS_PREGUNTAS })}
            </Link>
          </Boton>
        </div>
      )}
      {actual === 'visita' && <Visita terminar={terminar} />}
    </Tarjeta>
  )
}

/** Visita rápida: una diapositiva por parte de la aplicación, con un enlace para ir. */
function Visita({ terminar }: { terminar: () => void }) {
  const { t } = useTranslation()
  const [n, setN] = useState(0)
  const d = VISITA[n]!
  const Icono = d.icono
  const ultima = n === VISITA.length - 1
  return (
    <div className="space-y-3">
      <p className="text-sm font-semibold text-texto-suave">{t('primerosPasos.visita', { n: n + 1, total: VISITA.length })}</p>
      <div aria-live="polite" className="flex gap-4 rounded-2xl bg-superficie-2 p-4">
        <Icono aria-hidden className="size-10 shrink-0 text-marca" />
        <div className="space-y-1">
          <h3 className="font-bold">{t(`primerosPasos.diapositivas.${d.clave}.titulo`)}</h3>
          <p className="text-sm">{t(`primerosPasos.diapositivas.${d.clave}.texto`)}</p>
          <Link to={d.enlace} className="text-sm font-semibold text-marca underline">
            {t('primerosPasos.irAhi')}
          </Link>
        </div>
      </div>
      <div className="flex flex-wrap justify-between gap-2">
        <Boton variante="secundario" tamano="sm" onClick={() => setN(n - 1)} disabled={n === 0}>
          <ChevronLeft /> {t('primerosPasos.anterior')}
        </Boton>
        {ultima ? (
          <Boton tamano="sm" onClick={terminar}>
            <Check /> {t('primerosPasos.terminar')}
          </Boton>
        ) : (
          <Boton tamano="sm" onClick={() => setN(n + 1)}>
            {t('primerosPasos.siguiente')} <ChevronRight />
          </Boton>
        )}
      </div>
    </div>
  )
}
