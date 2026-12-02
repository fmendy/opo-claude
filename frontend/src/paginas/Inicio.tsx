import { useQuery } from '@tanstack/react-query'
import { ArrowRight, BarChart3, BookOpenCheck, CalendarDays, FileText, Shuffle, Users } from 'lucide-react'
import { motion } from 'motion/react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { useSesion } from '@/auth/sesion'
import { Boton } from '@/componentes/ui/boton'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { formatear } from '@/lib/formato'
import { MisIntentos } from '@/componentes/examen/MisIntentos'
import { TarjetaRacha } from '@/componentes/Motivacion'
import { TarjetaPlan } from '@/componentes/TarjetaPlan'
import { TarjetaHoy } from '@/componentes/TarjetaHoy'
import { PrimerosPasos } from '@/componentes/PrimerosPasos'
import { usePrimerosPasos } from '@/lib/primerosPasos'
import { useMisOposiciones, usePlanesEstudio } from '@/lib/misOposiciones'
import { useMisInvitaciones } from '@/lib/grupos'
import { useProgreso } from '@/lib/progreso'
import { EtiquetaPlazo } from '@/componentes/EtiquetaPlazo'

type Oposicion = components['schemas']['OposicionDto']

/**
 * Portada. Sin sesión: accesos rápidos y oposiciones con su convocatoria y sus exámenes.
 * Con sesión es el panel del usuario: exámenes en curso, progreso por oposición y lo mismo.
 */
export function Inicio() {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const cuentaBorrada = (useLocation().state as { cuentaBorrada?: boolean } | null)?.cuentaBorrada === true
  const oposiciones = useQuery({
    queryKey: ['oposiciones'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 50 } } })),
  })
  const examenes = useQuery({
    queryKey: ['examenes-oficiales', null],
    queryFn: async () => exigir(await api.GET('/api/v1/examenes/oficiales')),
  })
  // Las oposiciones que prepara el usuario, primero y marcadas
  const mias = new Set((useMisOposiciones().data ?? []).map((o) => o.id!))
  const listaOposiciones = [...(oposiciones.data?.contenido ?? [])].sort((a, b) => Number(mias.has(b.id!)) - Number(mias.has(a.id!)))
  const examenesPorOposicion = new Map<number, number>()
  for (const e of examenes.data ?? []) {
    if (e.oposicionId) examenesPorOposicion.set(e.oposicionId, (examenesPorOposicion.get(e.oposicionId) ?? 0) + 1)
  }

  return (
    <div className="space-y-10">
      {cuentaBorrada && (
        <p role="status" className="rounded-xl bg-acierto-suave p-3 text-sm font-semibold">
          {t('inicio.cuentaBorrada')}
        </p>
      )}
      <section className="relative overflow-hidden rounded-[2rem] bg-marca px-6 py-10 text-marca-contraste sm:px-10 sm:py-12">
        <div aria-hidden className="absolute -right-16 -top-16 size-64 rounded-full bg-acento/30 blur-2xl" />
        <div aria-hidden className="absolute -bottom-20 right-24 size-48 rounded-full bg-white/10 blur-xl" />
        <motion.div initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} className="relative max-w-xl">
          <h1 className="text-4xl font-extrabold sm:text-5xl">{usuario ? t('inicio.hola', { nick: usuario.nick }) : t('inicio.titulo')}</h1>
          <p className="mt-3 text-lg opacity-90">{usuario ? t('inicio.subtituloPanel') : t('inicio.subtitulo')}</p>
          <div className="mt-7 flex flex-wrap gap-3">
            <Boton variante="acento" tamano="lg" comoHijo>
              <Link to="/practicar">
                <Shuffle /> {t('inicio.preguntaAleatoria')}
              </Link>
            </Boton>
            <Boton variante="secundario" tamano="lg" comoHijo className="border-transparent">
              <Link to="/examenes">
                <BookOpenCheck /> {t('inicio.hacerExamen')}
              </Link>
            </Boton>
          </div>
        </motion.div>
      </section>

      {usuario && <Panel />}

      <section aria-labelledby="titulo-oposiciones">
        <h2 id="titulo-oposiciones" className="mb-4 text-2xl font-bold">
          {t('inicio.oposiciones')}
        </h2>
        {oposiciones.isPending ? (
          <div className="grid gap-4 sm:grid-cols-2" aria-busy="true" aria-label={t('comun.cargando')}>
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
            ))}
          </div>
        ) : oposiciones.isError ? (
          <Tarjeta className="text-fallo">{t('inicio.errorCarga')}</Tarjeta>
        ) : oposiciones.data.contenido?.length ? (
          <ul className="grid gap-4 sm:grid-cols-2">
            {listaOposiciones.map((o) => (
              <li key={o.id}>
                <TarjetaOposicion oposicion={o} examenes={examenesPorOposicion.get(o.id!) ?? 0} mia={mias.has(o.id!)} />
              </li>
            ))}
          </ul>
        ) : (
          <Tarjeta className="text-texto-suave">{t('inicio.sinOposiciones')}</Tarjeta>
        )}
      </section>
    </div>
  )
}

/** Oposición con su convocatoria más reciente (plazas y plazo) y accesos a practicar o examinarse. */
function TarjetaOposicion({ oposicion: o, examenes, mia }: { oposicion: Oposicion; examenes: number; mia: boolean }) {
  const { t } = useTranslation()
  const convocatorias = useQuery({
    queryKey: ['convocatorias', o.id],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones/{id}/convocatorias', { params: { path: { id: o.id! } } })),
  })
  const ultima = [...(convocatorias.data ?? [])].sort((a, b) => (b.fechaConvocatoria ?? '').localeCompare(a.fechaConvocatoria ?? ''))[0]
  const detalle = useQuery({
    queryKey: ['convocatoria', ultima?.id],
    enabled: ultima?.id !== undefined,
    queryFn: async () => exigir(await api.GET('/api/v1/convocatorias/{id}', { params: { path: { id: ultima!.id! } } })),
  })
  const plazo = detalle.data?.datos?.find((d) => d.tipo === 'PLAZO_SOLICITUD')?.valor
  return (
    <Tarjeta className="flex h-full flex-col gap-3">
      <div>
        <div className="flex flex-wrap gap-1.5">
          <Etiqueta>{o.nivelNombre}</Etiqueta>
          {mia && <Etiqueta className="bg-acento/20">{t('misOposiciones.laPreparas')}</Etiqueta>}
        </div>
        <h3 className="mt-2 text-lg font-bold">{o.titulo}</h3>
      </div>
      {ultima ? (
        <div className="space-y-1 text-sm">
          <p className="flex items-center gap-1.5 font-semibold">
            <CalendarDays aria-hidden className="size-4 text-marca" /> {ultima.titulo}
          </p>
          {ultima.plazasConvocadas && (
            <p className="flex items-center gap-1.5 text-texto-suave">
              <Users aria-hidden className="size-4" /> {t('inicio.plazas', { count: ultima.plazasConvocadas })}
            </p>
          )}
          {ultima.inicioSolicitud || ultima.finSolicitud ? (
            <EtiquetaPlazo inicio={ultima.inicioSolicitud} fin={ultima.finSolicitud} />
          ) : (
            plazo && <p className="line-clamp-2 text-texto-suave">{t('inicio.plazo', { plazo: plazo.replace(/\s*\(.*$/, '') })}</p>
          )}
        </div>
      ) : (
        o.descripcion && <p className="line-clamp-2 text-sm text-texto-suave">{o.descripcion}</p>
      )}
      <div className="mt-auto flex flex-wrap gap-2 pt-1">
        <Boton variante="secundario" tamano="sm" comoHijo>
          <Link to={`/practicar?oposicionId=${o.id}`}>
            <Shuffle /> {t('inicio.practicar')}
          </Link>
        </Boton>
        {examenes > 0 && (
          <Boton variante="secundario" tamano="sm" comoHijo>
            <Link to={`/examenes?oposicionId=${o.id}`}>
              <FileText /> {t('inicio.examenesOficiales', { count: examenes })}
            </Link>
          </Boton>
        )}
      </div>
    </Tarjeta>
  )
}

/** Panel del usuario: lo que tiene a medias y cómo va en cada oposición. */
function Panel() {
  const { t } = useTranslation()
  const resumen = useQuery({
    queryKey: ['estadisticas', 'resumen'],
    queryFn: async () => exigir(await api.GET('/api/v1/estadisticas/resumen')),
  })
  const porOposicion = useQuery({
    queryKey: ['estadisticas', 'oposiciones'],
    queryFn: async () => exigir(await api.GET('/api/v1/estadisticas/oposiciones')),
  })
  const cifras = resumen.data?.cifras
  const grupos = (porOposicion.data ?? []).filter((g) => (g.cifras?.respuestas ?? 0) > 0)
  const progreso = useProgreso()
  const invitaciones = useMisInvitaciones()
  const pasos = usePrimerosPasos()
  const mias = useMisOposiciones()
  const planes = usePlanesEstudio()
  // Primeros pasos: hasta que los termina o los salta, cuando ya se sabe qué ha hecho
  const mostrarPasos = !pasos.hecho && mias.isSuccess && planes.isSuccess && resumen.isSuccess
  const sinOposiciones = (mias.data ?? []).length === 0
  const nInvitaciones = invitaciones.data?.length ?? 0

  return (
    <div className="space-y-6">
      {nInvitaciones > 0 && (
        <Tarjeta className="flex flex-wrap items-center gap-4">
          <Users aria-hidden className="size-8 shrink-0 text-marca" />
          <p className="min-w-0 flex-1 font-bold">{t('misGrupos.avisoInicio', { count: nInvitaciones })}</p>
          <Boton variante="acento" comoHijo>
            <Link to="/mis-grupos">{t('misGrupos.verInvitaciones')}</Link>
          </Boton>
        </Tarjeta>
      )}
      {mostrarPasos && (
        <PrimerosPasos
          datos={{ oposiciones: mias.data!.length, planes: planes.data!.length, respuestas: cifras?.respuestas ?? 0 }}
          sinPlan={pasos.sinPlan}
          saltarPlan={pasos.saltarPlan}
          terminar={pasos.terminar}
        />
      )}
      {!(mostrarPasos && sinOposiciones) && (
        <>
          <TarjetaHoy />
          <div className="grid gap-6 lg:grid-cols-2 [&>*]:min-w-0">
            <TarjetaPlan />
            {progreso.data && <TarjetaRacha progreso={progreso.data} enlace />}
          </div>
        </>
      )}
      <div className="grid gap-6 lg:grid-cols-2 [&>*]:min-w-0">
        <section aria-labelledby="titulo-examenes-usuario" className="space-y-3">
          <div className="flex items-center justify-between gap-2">
            <h2 id="titulo-examenes-usuario" className="text-2xl font-bold">{t('inicio.tusExamenes')}</h2>
            <Link to="/examenes?vista=intentos" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
              {t('inicio.verTodos')} <ArrowRight aria-hidden className="size-4" />
            </Link>
          </div>
          <MisIntentos limite={4} />
        </section>

        <section aria-labelledby="titulo-progreso" className="space-y-3">
          <div className="flex items-center justify-between gap-2">
            <h2 id="titulo-progreso" className="text-2xl font-bold">{t('inicio.tuProgreso')}</h2>
            <Link to="/estadisticas" className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
              <BarChart3 aria-hidden className="size-4" /> {t('nav.estadisticas')}
            </Link>
          </div>
          <Tarjeta className="space-y-4">
            {cifras && (cifras.respuestas ?? 0) > 0 ? (
              <>
                <p className="text-sm">
                  {t('inicio.resumenRespuestas', {
                    count: cifras.respuestas ?? 0,
                    porcentaje: formatear(cifras.porcentajeAcierto ?? 0),
                  })}
                </p>
                <ul className="space-y-3">
                  {grupos.map((g) => {
                    const p = g.cifras?.porcentajeAcierto ?? 0
                    return (
                      <li key={g.id}>
                        <div className="flex justify-between gap-2 text-sm">
                          <span className="truncate font-semibold">{g.nombre}</span>
                          <span className="shrink-0">{formatear(p)} %</span>
                        </div>
                        <div
                          role="progressbar"
                          aria-label={t('inicio.aciertoEn', { nombre: g.nombre })}
                          aria-valuemin={0}
                          aria-valuemax={100}
                          aria-valuenow={Math.round(p)}
                          className="mt-1 h-2 overflow-hidden rounded-full bg-superficie-2"
                        >
                          <div className="h-full rounded-full bg-marca" style={{ width: `${Math.max(0, Math.min(100, p))}%` }} />
                        </div>
                        <p className="mt-0.5 text-xs text-texto-suave">{t('inicio.respuestas', { count: g.cifras?.respuestas ?? 0 })}</p>
                      </li>
                    )
                  })}
                </ul>
              </>
            ) : (
              <p className="text-sm text-texto-suave">{resumen.isPending ? t('comun.cargando') : t('inicio.sinProgreso')}</p>
            )}
          </Tarjeta>
        </section>
      </div>
    </div>
  )
}
