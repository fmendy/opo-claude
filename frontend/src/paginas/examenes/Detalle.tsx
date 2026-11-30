import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BookOpen, Download, ExternalLink, Pencil, Play, Shuffle, Timer } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { api, descargarFichero, exigir } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { TextoConTablas } from '@/componentes/examen/TextoConTablas'
import { Boton } from '@/componentes/ui/boton'
import { BotonEliminar, ErrorOperacion } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { formatearNota, formatearPuntos } from '@/lib/examenes'

/** Ficha de un examen oficial: datos, partes y botones para hacerlo o descargarlo. */
export function DetalleOficial() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const examen = useQuery({
    queryKey: ['examen-oficial', id],
    queryFn: async () => exigir(await api.GET('/api/v1/examenes/oficiales/{id}', { params: { path: { id } } })),
  })
  if (examen.isPending) return <p aria-busy="true">{t('comun.cargando')}</p>
  if (examen.isError) return <ErrorOperacion error={examen.error} />
  const e = examen.data
  const r = e.resumen ?? {}
  return (
    <div className="space-y-6">
      <div>
        <Etiqueta>{r.oposicionTitulo}</Etiqueta>
        <h1 className="mt-2 text-3xl font-extrabold">{r.titulo}</h1>
        <p className="text-texto-suave">
          {[r.convocatoriaTitulo, r.fecha && new Date(r.fecha).toLocaleDateString('es-ES')].filter(Boolean).join(' · ')}
        </p>
      </div>

      <Tarjeta className="space-y-4">
        <dl className="grid gap-3 text-sm sm:grid-cols-3">
          <Dato etiqueta={t('examenes.preguntas')} valor={String(r.numPreguntas ?? 0)} />
          <Dato etiqueta={t('examenes.duracion')} valor={r.duracionMinutos ? t('examenes.minutos', { count: r.duracionMinutos }) : t('examenes.sinLimite')} />
          <Dato etiqueta={t('examenes.puntuacion')} valor={t('examenes.puntuacionValor', { acierto: formatearPuntos(e.puntosAcierto), fallo: formatearPuntos(e.puntosFallo), blanco: formatearPuntos(e.puntosBlanco) })} />
        </dl>
        <NotaMinima examen={e} />
        {e.descripcion && <p className="text-sm leading-relaxed">{e.descripcion}</p>}
        {(e.secciones?.length ?? 0) > 0 && (
          <div>
            <h2 className="mb-2 font-bold">{t('examenes.partes')}</h2>
            <ul className="space-y-1 text-sm">
              {e.secciones!.map((s) => (
                <li key={s.id} className="flex flex-wrap items-center gap-2">
                  <span className="font-semibold">{s.titulo}</span>
                  <span className="text-texto-suave">{t('examenes.numPreguntas', { count: s.numPreguntas ?? 0 })}</span>
                  {s.obligatorio === false && <Etiqueta>{t('examenes.optativo')}</Etiqueta>}
                </li>
              ))}
            </ul>
            {(e.supuestosAResolver ?? 0) > 0 && (
              <p className="mt-2 text-sm text-texto-suave">{t('examenes.instruccionSupuestos', { count: e.supuestosAResolver ?? 1 })}</p>
            )}
          </div>
        )}
        {(e.enlaceCuestionario || e.enlacePlantilla) && (
          <p className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
            {e.enlaceCuestionario && <EnlaceExterno url={e.enlaceCuestionario} texto={t('examenes.cuestionarioOriginal')} />}
            {e.enlacePlantilla && <EnlaceExterno url={e.enlacePlantilla} texto={t('examenes.plantillaOficial')} />}
          </p>
        )}
      </Tarjeta>

      <Empezar examenOficialId={id} duracion={r.duracionMinutos} pdf={`/api/v1/examenes/oficiales/${id}/pdf`} nombrePdf={`examen-${id}.zip`} rutaSinSesion={`/examenes/sin-sesion/oficial/${id}`} />
      <SimulacroComoOficial examenOficialId={id} />
    </div>
  )
}

/** Ficha de una plantilla: reglas o preguntas, y los mismos botones. Su autor la edita o borra. */
export function DetallePlantilla() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const plantilla = useQuery({
    queryKey: ['plantilla', id],
    queryFn: async () => exigir(await api.GET('/api/v1/plantillas/{id}', { params: { path: { id } } })),
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/plantillas/{id}', { params: { path: { id }, query: { version: plantilla.data?.version } } })
      if (r.error) exigir(r)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['plantillas'] })
      navegar('/examenes?vista=mias')
    },
  })
  if (plantilla.isPending) return <p aria-busy="true">{t('comun.cargando')}</p>
  if (plantilla.isError) return <ErrorOperacion error={plantilla.error} />
  const p = plantilla.data
  const r = p.resumen ?? {}
  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <div className="flex flex-wrap gap-1.5">
            <Etiqueta>{r.aleatoria ? t('examenes.aleatoria') : t('examenes.fija')}</Etiqueta>
            <Etiqueta>{r.visibilidad === 'PUBLICA' ? t('examenes.publica') : t('examenes.privada')}</Etiqueta>
          </div>
          <h1 className="mt-2 text-3xl font-extrabold">{r.titulo}</h1>
        </div>
        {r.propia && (
          <div className="flex gap-2">
            <Boton variante="secundario" tamano="sm" comoHijo>
              <Link to={`/examenes/plantillas/${id}/editar`}>
                <Pencil /> {t('formulario.editar')}
              </Link>
            </Boton>
            <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />
          </div>
        )}
      </div>
      <ErrorOperacion error={eliminar.error} />

      <Tarjeta className="space-y-4">
        <dl className="grid gap-3 text-sm sm:grid-cols-3">
          <Dato etiqueta={t('examenes.preguntas')} valor={String(r.numPreguntas ?? 0)} />
          <Dato etiqueta={t('examenes.duracion')} valor={r.duracionMinutos ? t('examenes.minutos', { count: r.duracionMinutos }) : t('examenes.sinLimite')} />
          <Dato etiqueta={t('examenes.puntuacion')} valor={t('examenes.puntuacionValor', { acierto: formatearPuntos(p.puntosAcierto), fallo: formatearPuntos(p.puntosFallo), blanco: formatearPuntos(p.puntosBlanco) })} />
        </dl>
        {p.descripcion && <TextoConTablas texto={p.descripcion} />}
        {r.aleatoria ? (
          <div>
            <h2 className="mb-2 font-bold">{t('examenes.reglas')}</h2>
            <ul className="space-y-1 text-sm">
              {p.reglas?.map((g, i) => (
                <li key={i}>
                  {t('examenes.reglaTexto', { count: g.numPreguntas ?? 0, ambito: g.ambito ?? '?' })}{' '}
                  <span className={(g.disponibles ?? 0) < (g.numPreguntas ?? 0) ? 'font-semibold text-fallo' : 'text-texto-suave'}>
                    ({t('examenes.disponibles', { count: g.disponibles ?? 0 })})
                  </span>
                </li>
              ))}
            </ul>
          </div>
        ) : (
          <details>
            <summary className="cursor-pointer font-bold">{t('examenes.verPreguntas', { count: p.preguntas?.length ?? 0 })}</summary>
            <ol className="mt-2 list-decimal space-y-1 pl-6 text-sm">
              {p.preguntas?.map((q) => (
                <li key={q.preguntaId} className={q.disponible ? '' : 'text-texto-suave line-through'}>
                  {q.enunciado}
                </li>
              ))}
            </ol>
          </details>
        )}
      </Tarjeta>

      <Empezar plantillaId={id} duracion={r.duracionMinutos} pdf={`/api/v1/plantillas/${id}/pdf`} nombrePdf={`plantilla-${id}.zip`} rutaSinSesion={r.visibilidad === 'PUBLICA' ? `/examenes/sin-sesion/plantilla/${id}` : null} />
    </div>
  )
}

function Empezar({
  examenOficialId,
  plantillaId,
  duracion,
  pdf,
  nombrePdf,
  rutaSinSesion,
}: {
  examenOficialId?: number
  plantillaId?: number
  duracion?: number
  pdf: string
  nombrePdf: string
  rutaSinSesion: string | null
}) {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const navegar = useNavigate()
  const enCurso = useQuery({
    queryKey: ['intentos', 'en-curso', examenOficialId, plantillaId],
    enabled: !!usuario && examenOficialId !== undefined,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/intentos', { params: { query: { estado: 'EN_CURSO', examenOficialId, tamano: 5 } } })),
  })
  const empezar = useMutation({
    mutationFn: async (modo: 'ESTUDIO' | 'SIMULACRO') =>
      exigir(await api.POST('/api/v1/intentos', { body: { examenOficialId, plantillaId, modo } })),
    onSuccess: (i) => navegar(`/examenes/intentos/${i.id}`),
  })
  const descargar = useMutation({ mutationFn: () => descargarFichero(pdf, nombrePdf) })
  const abierto = enCurso.data?.contenido?.[0]

  return (
    <Tarjeta className="space-y-4">
      <h2 className="text-xl font-bold">{t('examenes.hacerlo')}</h2>
      {abierto && (
        <Boton variante="acento" comoHijo>
          <Link to={`/examenes/intentos/${abierto.id}`}>
            <Play /> {t('examenes.continuar', { n: abierto.respondidas ?? 0, total: abierto.total ?? 0 })}
          </Link>
        </Boton>
      )}
      {usuario ? (
        <div className="grid gap-3 sm:grid-cols-2">
          <OpcionModo icono={<BookOpen />} titulo={t('examenes.modoEstudio')} texto={t('examenes.modoEstudioTexto')} onClick={() => empezar.mutate('ESTUDIO')} deshabilitado={empezar.isPending} />
          <OpcionModo
            icono={<Timer />}
            titulo={t('examenes.modoSimulacro')}
            texto={duracion ? t('examenes.modoSimulacroTexto', { count: duracion }) : t('examenes.modoSimulacroSinTiempo')}
            onClick={() => empezar.mutate('SIMULACRO')}
            deshabilitado={empezar.isPending}
          />
        </div>
      ) : rutaSinSesion ? (
        <div className="space-y-3">
          <p className="text-sm text-texto-suave">{t('examenes.sinSesionExplicacion')}</p>
          <div className="flex flex-wrap gap-2">
            <Boton comoHijo>
              <Link to={rutaSinSesion}>
                <BookOpen /> {t('examenes.hacerSinCuenta')}
              </Link>
            </Boton>
            {duracion && (
              <Boton variante="secundario" comoHijo>
                <Link to={`${rutaSinSesion}?modo=SIMULACRO`}>
                  <Timer /> {t('examenes.hacerConTiempo', { count: duracion })}
                </Link>
              </Boton>
            )}
            <Boton variante="fantasma" comoHijo>
              <Link to="/entrar">{t('nav.entrar')}</Link>
            </Boton>
          </div>
        </div>
      ) : null}
      <div className="border-t border-borde pt-3">
        <Boton variante="secundario" tamano="sm" onClick={() => descargar.mutate()} disabled={descargar.isPending}>
          <Download /> {t('examenes.descargarPdf')}
        </Boton>
        <p className="mt-1 text-xs text-texto-suave">{t('examenes.pdfAyuda')}</p>
      </div>
      <ErrorOperacion error={empezar.error ?? descargar.error} />
    </Tarjeta>
  )
}

/** Nota mínima publicada del ejercicio y, si se exige por partes, la de cada una. */
function NotaMinima({ examen: e }: { examen: { notaMinima?: number | null; secciones?: { id?: number; titulo?: string; notaMinima?: number | null }[] } }) {
  const { t } = useTranslation()
  const partes = (e.secciones ?? []).filter((s) => s.notaMinima !== undefined && s.notaMinima !== null)
  if ((e.notaMinima === undefined || e.notaMinima === null) && partes.length === 0) return null
  return (
    <div className="text-sm">
      <span className="font-semibold">{t('examenes.notaMinima')}: </span>
      {e.notaMinima !== undefined && e.notaMinima !== null
        ? t('examenes.notaMinimaValor', { nota: formatearNota(e.notaMinima) })
        : `${t('examenes.notaMinimaPorPartes')}: ${partes.map((s) => `${s.titulo} ${formatearNota(s.notaMinima)}`).join(' · ')}`}
    </div>
  )
}

/** Genera con preguntas del banco un examen con la estructura del ejercicio oficial (solo con sesión). */
function SimulacroComoOficial({ examenOficialId }: { examenOficialId: number }) {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const navegar = useNavigate()
  const generar = useMutation({
    mutationFn: async () =>
      exigir(await api.POST('/api/v1/examenes/oficiales/{id}/simulacro', { params: { path: { id: examenOficialId } }, body: { modo: 'SIMULACRO' } })),
    onSuccess: (i) => navegar(`/examenes/intentos/${i.id}`),
  })
  if (!usuario) return null
  return (
    <Tarjeta className="space-y-3">
      <OpcionModo icono={<Shuffle />} titulo={t('examenes.simulacroComoOficial')} texto={t('examenes.simulacroComoOficialTexto')} onClick={() => generar.mutate()} deshabilitado={generar.isPending} />
      <ErrorOperacion error={generar.error} />
    </Tarjeta>
  )
}

function OpcionModo({ icono, titulo, texto, onClick, deshabilitado }: { icono: ReactNode; titulo: string; texto: string; onClick: () => void; deshabilitado: boolean }) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={deshabilitado}
      className="flex items-start gap-3 rounded-2xl border-2 border-borde bg-superficie p-4 text-left transition-colors hover:border-marca disabled:opacity-60 [&_svg]:size-6 [&_svg]:shrink-0 [&_svg]:text-marca"
    >
      {icono}
      <span>
        <span className="block font-bold">{titulo}</span>
        <span className="block text-sm text-texto-suave">{texto}</span>
      </span>
    </button>
  )
}

function Dato({ etiqueta, valor }: { etiqueta: string; valor: string }) {
  return (
    <div>
      <dt className="text-xs font-semibold text-texto-suave">{etiqueta}</dt>
      <dd className="font-semibold">{valor}</dd>
    </div>
  )
}

function EnlaceExterno({ url, texto }: { url: string; texto: string }) {
  const { t } = useTranslation()
  if (!/^https?:\/\//i.test(url)) return null
  return (
    <a href={url} target="_blank" rel="noopener noreferrer nofollow" className="inline-flex items-center gap-1 font-semibold text-marca underline">
      {texto}
      <ExternalLink aria-hidden className="size-3.5" />
      <span className="sr-only">{t('pregunta.abreNuevaVentana')}</span>
    </a>
  )
}
