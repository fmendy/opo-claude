import { CalendarCheck, Shuffle } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ElegirMisOposiciones } from '@/componentes/MisOposiciones'
import { Boton } from '@/componentes/ui/boton'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { enlacePracticaTemas, useMisOposiciones, usePlanesEstudio } from '@/lib/misOposiciones'

/**
 * Tarjeta del inicio: si el usuario aún no ha dicho qué oposición prepara, se lo pregunta; si ya
 * lo ha hecho, muestra los temas de esta semana de su plan más próximo (o le invita a crear uno).
 */
export function TarjetaPlan() {
  const { t } = useTranslation()
  const mias = useMisOposiciones()
  const planes = usePlanesEstudio()
  if (mias.isPending || planes.isPending) return null
  if ((mias.data ?? []).length === 0) {
    return (
      <Tarjeta className="space-y-3">
        <h2 className="text-xl font-bold">{t('misOposiciones.pregunta')}</h2>
        <p className="text-sm text-texto-suave">{t('misOposiciones.explicacion')}</p>
        <ElegirMisOposiciones />
      </Tarjeta>
    )
  }
  const plan = (planes.data ?? []).find((p) => (p.diasParaExamen ?? -1) >= 0)
  if (!plan) {
    return (
      <Tarjeta className="flex flex-wrap items-center gap-4">
        <CalendarCheck aria-hidden className="size-8 shrink-0 text-marca" />
        <div className="min-w-0 flex-1">
          <p className="font-bold">{t('plan.tarjetaTitulo')}</p>
          <p className="text-sm text-texto-suave">{t('plan.tarjetaCrear')}</p>
        </div>
        <Boton variante="secundario" comoHijo>
          <Link to="/plan">{t('plan.crearPlan')}</Link>
        </Boton>
      </Tarjeta>
    )
  }
  const temas = plan.temasSemana ?? []
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="flex items-center gap-2 text-xl font-bold">
          <CalendarCheck aria-hidden className="size-6 text-marca" /> {t('plan.tarjetaTitulo')}
        </h2>
        <span className="text-sm font-semibold text-texto-suave">{t('plan.diasParaExamen', { count: plan.diasParaExamen ?? 0 })}</span>
      </div>
      <p className="text-sm">
        {plan.oposicionTitulo}
        {(plan.semanaActual ?? 0) >= 1 && <> · {t('plan.tarjetaSemana', { n: plan.semanaActual, total: plan.semanas })}</>}
      </p>
      {temas.length > 0 ? (
        <ul className="space-y-1 text-sm">
          {temas.map((tm) => (
            <li key={tm.temaId} className={tm.completado ? 'text-texto-suave line-through' : ''}>
              {t('plan.tema', { n: tm.numero, titulo: tm.titulo })}
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-sm text-texto-suave">{t('plan.tarjetaSinTemas')}</p>
      )}
      <div className="flex flex-wrap gap-2">
        {temas.length > 0 && (
          <Boton tamano="sm" comoHijo>
            <Link to={enlacePracticaTemas(plan.oposicionId, temas.map((tm) => tm.temaId!))}>
              <Shuffle /> {t('plan.practicarSemana')}
            </Link>
          </Boton>
        )}
        <Boton tamano="sm" variante="secundario" comoHijo>
          <Link to={`/plan/${plan.id}`}>{t('plan.verPlan')}</Link>
        </Boton>
      </div>
    </Tarjeta>
  )
}
