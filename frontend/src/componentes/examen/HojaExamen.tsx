import { AlertTriangle, Check, ExternalLink, HelpCircle, X } from 'lucide-react'
import { memo } from 'react'
import { useTranslation } from 'react-i18next'
import { ElegirMotivo } from '@/componentes/ElegirMotivo'
import { TextoConTablas } from '@/componentes/examen/TextoConTablas'
import { Boton } from '@/componentes/ui/boton'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { formatearPuntos, LETRAS, type PreguntaIntento, type Respuestas, type Seccion } from '@/lib/examenes'
import { cn } from '@/lib/utils'

export interface PropsHojaExamen {
  secciones: Seccion[]
  supuestosAResolver?: number | null
  preguntas: PreguntaIntento[]
  respuestas: Respuestas
  /** Secciones optativas elegidas. */
  elegidos: number[]
  /** Sin esta función la hoja es de solo lectura (examen corregido). */
  alResponder?: (orden: number, opcionId: number | null) => void
  alElegir?: (ids: number[]) => void
  /** Modo estudio: comprobar una pregunta en el momento. */
  alComprobar?: (orden: number) => void
  comprobando?: number | null
  /** Tras corregir: mostrar solo las falladas y en blanco. */
  soloFalladas?: boolean
  /** Preguntas marcadas con «Dudo» (por orden). */
  dudosas?: ReadonlySet<number>
  /** Marcar o desmarcar «Dudo»; sin esta función no se muestra el botón. */
  alDudar?: (orden: number, dudosa: boolean) => void
  /** Tras corregir: preguntar por qué se falló cada pregunta (cuaderno de errores). */
  clasificarFallos?: boolean
}

/**
 * Todas las preguntas de un examen a la vez (plan §7.2), agrupadas por sección con su
 * enunciado (supuesto o tabla). Cada pregunta es un grupo de radios nativo: se responde con
 * el teclado y el lector de pantalla anuncia la pregunta y las opciones.
 */
export function HojaExamen(props: PropsHojaExamen) {
  const { secciones, preguntas } = props
  const sinSeccion = preguntas.filter((p) => p.seccionId === undefined || p.seccionId === null)
  return (
    <div className="space-y-6">
      {sinSeccion.length > 0 && <ListaPreguntas {...props} preguntas={sinSeccion} />}
      {secciones.map((s) => {
        const deSeccion = preguntas.filter((p) => p.seccionId === s.id)
        return deSeccion.length > 0 ? <BloqueSeccion key={s.id} seccion={s} {...props} preguntas={deSeccion} /> : null
      })}
    </div>
  )
}

function BloqueSeccion({ seccion, ...props }: PropsHojaExamen & { seccion: Seccion }) {
  const { t } = useTranslation()
  const { elegidos, alElegir, supuestosAResolver } = props
  const optativa = seccion.obligatorio === false
  const elegida = seccion.id !== undefined && elegidos.includes(seccion.id)
  const maximo = supuestosAResolver ?? 1
  const lleno = !elegida && elegidos.length >= maximo
  return (
    <section aria-labelledby={`seccion-${seccion.id}`} className="space-y-4">
      <Tarjeta className={cn('space-y-3', optativa && elegida && 'border-marca')}>
        <div className="flex flex-wrap items-center gap-2">
          <h2 id={`seccion-${seccion.id}`} className="text-xl font-bold">
            {seccion.titulo}
          </h2>
          {optativa && <Etiqueta>{t('examenes.optativo')}</Etiqueta>}
          {seccion.puntosAcierto != null && (
            <Etiqueta>
              {t('examenes.puntuacionSeccion', {
                acierto: formatearPuntos(seccion.puntosAcierto),
                fallo: formatearPuntos(seccion.puntosFallo ?? 0),
              })}
            </Etiqueta>
          )}
        </div>
        {seccion.enunciado && (
          <details open={(seccion.enunciado?.length ?? 0) < 4000}>
            <summary className="cursor-pointer text-sm font-semibold text-marca">{t('examenes.enunciado')}</summary>
            <TextoConTablas texto={seccion.enunciado} className="mt-2" />
          </details>
        )}
        {optativa && alElegir && seccion.id !== undefined && (
          <label className={cn('flex items-center gap-2 text-sm font-semibold', lleno && 'opacity-60')}>
            <input
              type="checkbox"
              className="size-5 accent-[var(--marca)]"
              checked={elegida}
              disabled={lleno}
              onChange={(e) =>
                alElegir(e.target.checked ? [...elegidos, seccion.id!] : elegidos.filter((x) => x !== seccion.id))
              }
            />
            {t('examenes.resuelvoEsteSupuesto')}
            {lleno && <span className="font-normal text-texto-suave">({t('examenes.yaElegiste', { count: maximo })})</span>}
          </label>
        )}
      </Tarjeta>
      <ListaPreguntas {...props} />
    </section>
  )
}

function ListaPreguntas(props: PropsHojaExamen) {
  const { preguntas, respuestas, alResponder, alComprobar, comprobando, soloFalladas, dudosas, alDudar, clasificarFallos } = props
  const visibles = soloFalladas ? preguntas.filter((p) => p.solucion && p.solucion.acierto === false) : preguntas
  return (
    <ol className="space-y-4">
      {visibles.map((p) => (
        <PreguntaExamen
          key={p.orden}
          pregunta={p}
          elegida={respuestas[p.orden!] ?? null}
          alResponder={alResponder}
          alComprobar={alComprobar}
          comprobando={comprobando === p.orden}
          dudosa={dudosas?.has(p.orden!) ?? false}
          alDudar={alDudar}
          clasificar={!!clasificarFallos}
        />
      ))}
    </ol>
  )
}

const PreguntaExamen = memo(function PreguntaExamen({
  pregunta: p,
  elegida,
  alResponder,
  alComprobar,
  comprobando,
  dudosa,
  alDudar,
  clasificar,
}: {
  pregunta: PreguntaIntento
  elegida: number | null
  alResponder?: (orden: number, opcionId: number | null) => void
  alComprobar?: (orden: number) => void
  comprobando: boolean
  dudosa: boolean
  alDudar?: (orden: number, dudosa: boolean) => void
  clasificar: boolean
}) {
  const { t } = useTranslation()
  const orden = p.orden!
  const solucion = p.solucion
  const bloqueada = !alResponder || p.comprobada || !!solucion
  const desarrollo = p.tipo === 'DESARROLLO'
  const nombre = `pregunta-${orden}`
  return (
    <li id={nombre} className="scroll-mt-36">
      <Tarjeta className="p-4 sm:p-5">
        <fieldset>
          <legend className="flex gap-2 text-base font-semibold leading-snug">
            <span className="shrink-0 text-marca">{orden}.</span>
            <span className="whitespace-pre-line">{p.enunciado}</span>
          </legend>
          {dudosa && (bloqueada || !alDudar) && (
            <p className="mt-1">
              <Etiqueta className="gap-1 bg-acento/15">
                <HelpCircle aria-hidden className="size-3.5" /> {t('examenes.dudabas')}
              </Etiqueta>
            </p>
          )}
          {p.numeroOriginal && p.numeroOriginal !== String(orden) && (
            <p className="mt-1 text-xs text-texto-suave">{t('examenes.numeroOriginal', { numero: p.numeroOriginal })}</p>
          )}
          {p.obsoleta && (
            <p role="note" className="mt-2 flex gap-2 rounded-xl border border-acento bg-acento/10 px-3 py-2 text-sm">
              <AlertTriangle aria-hidden className="mt-0.5 size-4 shrink-0 text-acento" />
              <span>
                <strong>{t('examenes.normativaNoVigente')}</strong> {t('examenes.normativaNoVigenteTexto')}
                {p.motivoObsoleta && <> {p.motivoObsoleta}</>}
              </span>
            </p>
          )}
          {desarrollo ? (
            <p className="mt-3 text-sm text-texto-suave">{t('examenes.desarrolloSinCorreccion')}</p>
          ) : (
            <div className="mt-3 grid gap-2">
              {p.opciones?.map((o, i) => {
                const esElegida = elegida === o.id
                const esCorrecta = !!solucion && o.id === solucion.opcionCorrectaId
                const esFallo = !!solucion && esElegida && !esCorrecta
                return (
                  <label
                    key={o.id}
                    className={cn(
                      'flex min-h-11 items-start gap-3 rounded-xl border-2 px-3 py-2 text-sm transition-colors has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-marca',
                      bloqueada ? 'cursor-default' : 'cursor-pointer hover:border-marca/50',
                      !solucion && esElegida && 'border-marca bg-marca-suave',
                      !solucion && !esElegida && 'border-borde',
                      esCorrecta && 'border-acierto bg-acierto-suave',
                      esFallo && 'border-fallo bg-fallo-suave',
                      solucion && !esCorrecta && !esFallo && 'border-borde opacity-70',
                    )}
                  >
                    <input
                      type="radio"
                      name={nombre}
                      value={o.id}
                      checked={esElegida}
                      disabled={bloqueada}
                      onChange={() => alResponder?.(orden, o.id!)}
                      className="sr-only"
                    />
                    <span
                      aria-hidden
                      className={cn(
                        'grid size-6 shrink-0 place-items-center rounded-full text-xs font-bold',
                        esCorrecta ? 'bg-acierto text-white' : esFallo ? 'bg-fallo text-white' : esElegida ? 'bg-marca text-marca-contraste' : 'bg-superficie-2 text-texto-suave',
                      )}
                    >
                      {esCorrecta ? <Check className="size-3.5" /> : esFallo ? <X className="size-3.5" /> : LETRAS[i]}
                    </span>
                    <span className="flex-1 pt-0.5">{o.texto}</span>
                    {esCorrecta && <span className="sr-only">{t('examenes.opcionCorrecta')}</span>}
                    {esFallo && <span className="sr-only">{t('examenes.tuRespuestaIncorrecta')}</span>}
                  </label>
                )
              })}
            </div>
          )}
        </fieldset>

        {/* «Comprobar» va primero para que no se mueva al aparecer «Dejar en blanco» */}
        {!bloqueada && !desarrollo && (
          <div className="mt-3 flex flex-wrap gap-2">
            {alComprobar && (
              <Boton variante="secundario" tamano="sm" onClick={() => alComprobar(orden)} disabled={comprobando}>
                {t('examenes.comprobar')}
              </Boton>
            )}
            {alDudar && (
              <Boton
                variante="secundario"
                tamano="sm"
                onClick={() => alDudar(orden, !dudosa)}
                aria-pressed={dudosa}
                title={t('pregunta.dudoAyuda')}
                className={cn(dudosa && 'border-acento bg-acento/15')}
              >
                <HelpCircle aria-hidden /> {t('pregunta.dudo')}
              </Boton>
            )}
            {elegida !== null && (
              <Boton variante="fantasma" tamano="sm" onClick={() => alResponder?.(orden, null)}>
                {t('examenes.dejarEnBlanco')}
              </Boton>
            )}
          </div>
        )}
        {!bloqueada && desarrollo && alComprobar && (
          <Boton variante="secundario" tamano="sm" className="mt-3" onClick={() => alComprobar(orden)} disabled={comprobando}>
            {t('examenes.verOrientacion')}
          </Boton>
        )}

        {solucion && (
          <div aria-live="polite" className="mt-3 space-y-2">
            {!desarrollo && (
              <p className={cn('text-sm font-bold', solucion.acierto ? 'text-acierto' : elegida === null ? 'text-texto-suave' : 'text-fallo')}>
                {solucion.acierto === null || solucion.acierto === undefined
                  ? t('examenes.noEvaluada')
                  : solucion.acierto
                    ? t('pregunta.correcta')
                    : elegida === null
                      ? t('pregunta.enBlanco')
                      : t('pregunta.incorrecta')}
              </p>
            )}
            {(solucion.explicacion || (solucion.fundamentos?.length ?? 0) > 0) && (
              <details className="rounded-xl bg-superficie-2 px-3 py-2 text-sm" open={desarrollo}>
                <summary className="cursor-pointer font-semibold">{t('pregunta.explicacion')}</summary>
                {solucion.explicacion && <p className="mt-1 whitespace-pre-line">{solucion.explicacion}</p>}
                {solucion.fundamentos?.map((f, i) => (
                  <p key={i} className="mt-1 text-texto-suave">
                    {t('pregunta.fundamento')}:{' '}
                    {f.url && /^https?:\/\//i.test(f.url) ? (
                      <a href={f.url} target="_blank" rel="noopener noreferrer nofollow" className="inline-flex items-center gap-1 font-semibold text-marca underline">
                        {[f.normaTitulo, f.articulo].filter(Boolean).join(', ')}
                        <ExternalLink aria-hidden className="size-3.5" />
                        <span className="sr-only">{t('pregunta.abreNuevaVentana')}</span>
                      </a>
                    ) : (
                      [f.normaTitulo, f.articulo].filter(Boolean).join(', ')
                    )}
                  </p>
                ))}
              </details>
            )}
            {clasificar && solucion.acierto === false && p.preguntaId !== undefined && (
              <ElegirMotivo preguntaId={p.preguntaId} compacto />
            )}
          </div>
        )}
      </Tarjeta>
    </li>
  )
})

/** Mapa de preguntas para saltar a cualquiera; el color indica su estado. */
export function IndicePreguntas({
  preguntas,
  respuestas,
  dudosas,
}: {
  preguntas: PreguntaIntento[]
  respuestas: Respuestas
  dudosas?: ReadonlySet<number>
}) {
  const { t } = useTranslation()
  return (
    <nav aria-label={t('examenes.indice')}>
      <ol className="grid grid-cols-[repeat(auto-fill,minmax(2.5rem,1fr))] gap-1.5">
        {preguntas.map((p) => {
          const orden = p.orden!
          const respondida = respuestas[orden] !== null && respuestas[orden] !== undefined
          const acierto = p.solucion?.acierto
          const dudosa = dudosas?.has(orden) ?? false
          return (
            <li key={orden}>
              <a
                href={`#pregunta-${orden}`}
                className={cn(
                  'relative grid h-9 place-items-center rounded-lg border text-xs font-semibold',
                  acierto === true
                    ? 'border-acierto bg-acierto-suave'
                    : acierto === false && respondida
                      ? 'border-fallo bg-fallo-suave'
                      : respondida
                        ? 'border-marca bg-marca-suave'
                        : 'border-borde bg-superficie text-texto-suave',
                )}
              >
                {orden}
                {dudosa && (
                  <span aria-hidden className="absolute -right-1 -top-1 grid size-4 place-items-center rounded-full bg-acento text-[0.6rem] text-acento-contraste">
                    ?
                  </span>
                )}{' '}
                {dudosa && <span className="sr-only">{t('examenes.dudosa')}, </span>}
                <span className="sr-only">
                  {acierto === true ? t('pregunta.correcta') : acierto === false && respondida ? t('pregunta.incorrecta') : respondida ? t('examenes.respondida') : t('examenes.sinResponder')}
                </span>
              </a>
            </li>
          )
        })}
      </ol>
    </nav>
  )
}
