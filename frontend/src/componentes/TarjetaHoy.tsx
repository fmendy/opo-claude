import { useQuery } from '@tanstack/react-query'
import { BookOpenCheck, CalendarCheck, CheckCircle2, Circle, NotebookPen, Repeat, Target, Timer, type LucideIcon } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { tareasDeHoy, type ClaveTarea } from '@/lib/hoy'
import { usePlanesEstudio } from '@/lib/misOposiciones'
import { useProgreso } from '@/lib/progreso'
import { zonaUsuario } from '@/lib/repaso'
import { horas } from '@/lib/temporizador'
import { cn } from '@/lib/utils'

const ICONOS: Record<ClaveTarea, LucideIcon> = {
  examen: BookOpenCheck,
  repaso: Repeat,
  plan: CalendarCheck,
  objetivo: Target,
  errores: NotebookPen,
  estudio: Timer,
}

/**
 * «Hoy»: qué toca hacer ahora, en orden (el examen a medias, el repaso hasta el tope, los temas de la
 * semana, el objetivo diario, clasificar los fallos y estudiar), con un botón para cada cosa y lo ya
 * hecho al final.
 */
export function TarjetaHoy() {
  const { t } = useTranslation()
  const repaso = useQuery({
    queryKey: ['repaso', 'hoy'],
    queryFn: async () => exigir(await api.GET('/api/v1/repaso/hoy', { params: { query: { zona: zonaUsuario() } } })),
  })
  const enCurso = useQuery({
    queryKey: ['intentos', 'EN_CURSO'],
    queryFn: async () => exigir(await api.GET('/api/v1/intentos', { params: { query: { estado: 'EN_CURSO', tamano: 1 } } })),
  })
  const cuaderno = useQuery({ queryKey: ['cuaderno-errores', null], queryFn: async () => exigir(await api.GET('/api/v1/cuaderno-errores')) })
  const estudio = useQuery({
    queryKey: ['resumen-estudio', 1],
    queryFn: async () => exigir(await api.GET('/api/v1/sesiones-estudio/resumen', { params: { query: { dias: 1, zona: zonaUsuario() } } })),
  })
  const progreso = useProgreso()
  const planes = usePlanesEstudio()
  if (repaso.isPending || progreso.isPending || planes.isPending) {
    return <div aria-busy="true" aria-label={t('comun.cargando')} className="h-48 animate-pulse rounded-tarjeta bg-superficie-2" />
  }
  const examen = (enCurso.data?.contenido ?? [])[0]
  const plan = (planes.data ?? []).find((p) => (p.diasParaExamen ?? -1) >= 0)
  const preferencias = progreso.data?.preferencias
  const tareas = tareasDeHoy({
    examen: examen ? { id: examen.id!, titulo: examen.titulo ?? '' } : null,
    repaso: repaso.data
      ? { pendientes: repaso.data.pendientesHoy ?? 0, hechas: repaso.data.hechasHoy ?? 0, limite: repaso.data.limiteDiario }
      : null,
    plan: plan ? { id: plan.id!, oposicionId: plan.oposicionId!, temas: (plan.temasSemana ?? []).map((x) => ({ temaId: x.temaId!, completado: x.completado ?? false })) } : null,
    objetivo: preferencias?.activa ? { hoy: progreso.data?.hoy ?? 0, objetivo: preferencias.objetivoDiario ?? 0 } : null,
    sinClasificar: cuaderno.data?.sinClasificar ?? 0,
    minutosEstudio: estudio.data?.minutosHoy ?? 0,
  })
  const hechas = tareas.filter((x) => x.hecha).length
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="text-xl font-bold">{t('hoy.titulo')}</h2>
        <span className="text-sm font-semibold text-texto-suave">{t('hoy.hechas', { hechas, total: tareas.length })}</span>
      </div>
      <ul className="divide-y divide-borde">
        {tareas.map((x) => {
          const Icono = ICONOS[x.clave]
          const texto = t(`hoy.${x.clave}.${x.hecha ? 'hecha' : 'pendiente'}`, { count: x.n, titulo: x.titulo, tiempo: horas(x.n) })
          return (
            <li key={x.clave} className="flex items-center gap-3 py-2.5">
              {x.hecha ? (
                <CheckCircle2 aria-hidden className="size-5 shrink-0 text-acierto" />
              ) : (
                <Circle aria-hidden className="size-5 shrink-0 text-texto-suave" />
              )}
              <Icono aria-hidden className={cn('size-5 shrink-0', x.hecha ? 'text-texto-suave' : 'text-marca')} />
              <span className={cn('min-w-0 flex-1 text-sm', x.hecha ? 'text-texto-suave' : 'font-semibold')}>
                {x.hecha && <span className="sr-only">{t('hoy.hecho')}: </span>}
                {texto}
              </span>
              <Link
                to={x.enlace}
                className={cn(
                  'shrink-0 rounded-full px-3 py-1.5 text-xs font-semibold',
                  x.hecha ? 'text-marca underline' : 'bg-marca text-marca-contraste hover:bg-marca-hover',
                )}
              >
                {t(`hoy.${x.clave}.boton${x.hecha ? 'Hecha' : ''}`)}
              </Link>
            </li>
          )
        })}
      </ul>
    </Tarjeta>
  )
}
