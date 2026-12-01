import { AlertTriangle, Check, ExternalLink, HelpCircle, X } from 'lucide-react'
import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import { useCallback, useEffect, useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { MetadatosPregunta, type Metadatos } from '@/componentes/MetadatosPregunta'
import { Boton } from '@/componentes/ui/boton'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'

export interface OpcionPregunta {
  id: number
  texto: string
}

/** Resultado de corregir: lo devuelve el servidor, nunca viaja antes de responder. */
export interface Correccion {
  /** null en preguntas de desarrollo, que no se corrigen. */
  opcionCorrectaId: number | null
  explicacion?: string | null
  /** Norma y artículo de los que sale la respuesta, con enlace para comprobarlo. */
  fundamentos?: Fundamento[]
  /** Aviso opcional bajo el resultado (p. ej. "entra para guardar tus respuestas"). */
  nota?: string | null
}

export interface Fundamento {
  texto: string
  url?: string | null
}

/** Solo se enlazan direcciones web: nunca javascript: u otros esquemas. */
const esWeb = (url?: string | null): url is string => !!url && /^https?:\/\//i.test(url)

export interface PropsTarjetaPregunta {
  enunciado: string
  /** Opciones ya barajadas por el servidor; se muestran en este orden. Vacío en desarrollo. */
  opciones: OpcionPregunta[]
  tipo?: 'TEST' | 'DESARROLLO'
  /** Oposiciones, temas y categorías: se muestran compactos bajo las respuestas. */
  metadatos?: Metadatos
  /** Aviso sobre la pregunta (p. ej. pendiente de revisar por un cambio normativo). */
  aviso?: string
  /** opcionId null = en blanco (o desarrollo); dudosa = el usuario marcó «Dudo». */
  corregir: (opcionId: number | null, dudosa: boolean) => Promise<Correccion>
  alSiguiente?: () => void
  /** Muestra el botón «Dudo» (solo con sesión: la marca se guarda con la respuesta). */
  permiteDudar?: boolean
}

const LETRAS = 'ABCDEF'

/**
 * Tarjeta de pregunta: elegir, corregir y ver la explicación. Las de desarrollo no se
 * corrigen: muestran la orientación para que el usuario se compare.
 * Accesible con teclado (1–6 o A–F para elegir, Intro para corregir) y lector de pantalla.
 */
export function TarjetaPregunta({
  enunciado,
  opciones,
  tipo = 'TEST',
  metadatos = {},
  aviso,
  corregir,
  alSiguiente,
  permiteDudar = false,
}: PropsTarjetaPregunta) {
  const { t } = useTranslation()
  const id = useId()
  const reducido = useReducedMotion()
  const [elegida, setElegida] = useState<number | null>(null)
  const [dudosa, setDudosa] = useState(false)
  const [correccion, setCorreccion] = useState<Correccion | null>(null)
  const [enviando, setEnviando] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const desarrollo = tipo === 'DESARROLLO'
  const corregida = correccion !== null
  const acertada = corregida && !desarrollo && elegida !== null && elegida === correccion.opcionCorrectaId

  const enviar = useCallback(
    async (enBlanco = false) => {
      if (corregida || enviando || (!desarrollo && !enBlanco && elegida === null)) return
      setEnviando(true)
      setError(null)
      try {
        const opcion = desarrollo || enBlanco ? null : elegida
        setCorreccion(await corregir(opcion, permiteDudar && dudosa && opcion !== null))
      } catch (e) {
        setError(e instanceof Error ? e.message : String(e))
      } finally {
        setEnviando(false)
      }
    },
    [elegida, corregida, enviando, desarrollo, corregir, permiteDudar, dudosa],
  )

  useEffect(() => {
    const alPulsar = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement || e.target instanceof HTMLSelectElement) return
      const tecla = e.key.toUpperCase()
      const indice = /^[1-6]$/.test(tecla) ? Number(tecla) - 1 : LETRAS.indexOf(tecla)
      if (!corregida && !desarrollo && indice >= 0 && indice < opciones.length) {
        setElegida(opciones[indice]!.id)
      } else if (e.key === 'Enter') {
        if (corregida) alSiguiente?.()
        else void enviar()
      }
    }
    window.addEventListener('keydown', alPulsar)
    return () => window.removeEventListener('keydown', alPulsar)
  }, [opciones, corregida, desarrollo, enviar, alSiguiente])

  return (
    <Tarjeta className="relative overflow-hidden">
      {aviso && (
        <p role="note" className="mb-3 flex gap-2 rounded-xl bg-acento/10 px-3 py-2 text-sm">
          <AlertTriangle aria-hidden className="mt-0.5 size-4 shrink-0 text-acento" /> {aviso}
        </p>
      )}

      <h2 id={`${id}-enunciado`} className="whitespace-pre-line text-xl font-semibold leading-snug sm:text-2xl">
        {enunciado}
      </h2>

      {!desarrollo && (
        <div role="radiogroup" aria-labelledby={`${id}-enunciado`} className="mt-5 grid gap-3">
          {opciones.map((o, i) => {
            const esElegida = elegida === o.id
            const esCorrecta = corregida && o.id === correccion.opcionCorrectaId
            const esFallo = corregida && esElegida && !esCorrecta
            return (
              <motion.button
                key={o.id}
                type="button"
                role="radio"
                aria-checked={esElegida}
                disabled={corregida}
                onClick={() => setElegida(o.id)}
                animate={esFallo && !reducido ? { x: [0, -8, 8, -5, 5, 0] } : { x: 0 }}
                transition={{ duration: 0.4 }}
                whileTap={corregida || reducido ? undefined : { scale: 0.98 }}
                className={cn(
                  'flex min-h-14 w-full items-center gap-3 rounded-2xl border-2 px-4 py-3 text-left text-base transition-colors',
                  'disabled:cursor-default',
                  !corregida && !esElegida && 'border-borde bg-superficie hover:border-marca/50 hover:bg-marca-suave/40',
                  !corregida && esElegida && 'border-marca bg-marca-suave',
                  esCorrecta && 'border-acierto bg-acierto-suave',
                  esFallo && 'border-fallo bg-fallo-suave',
                  corregida && !esCorrecta && !esFallo && 'border-borde opacity-60',
                )}
              >
                <span
                  aria-hidden
                  className={cn(
                    'grid size-8 shrink-0 place-items-center rounded-full text-sm font-bold',
                    esCorrecta
                      ? 'bg-acierto text-white'
                      : esFallo
                        ? 'bg-fallo text-white'
                        : esElegida
                          ? 'bg-marca text-marca-contraste'
                          : 'bg-superficie-2 text-texto-suave',
                  )}
                >
                  {esCorrecta ? <Check className="size-4" /> : esFallo ? <X className="size-4" /> : LETRAS[i]}
                </span>
                <span className="flex-1">{o.texto}</span>
              </motion.button>
            )
          })}
        </div>
      )}

      <div aria-live="polite" className="mt-5">
        <AnimatePresence mode="wait">
          {corregida ? (
            <motion.div
              key="resultado"
              initial={reducido ? false : { opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              className="space-y-3"
            >
              <p
                className={cn(
                  'font-titulo text-lg font-bold',
                  desarrollo ? 'text-marca' : acertada ? 'text-acierto' : 'text-fallo',
                )}
              >
                {desarrollo
                  ? t('pregunta.orientacion')
                  : acertada
                    ? t('pregunta.correcta')
                    : elegida === null
                      ? t('pregunta.enBlanco')
                      : t('pregunta.incorrecta')}
              </p>
              {acertada && permiteDudar && dudosa && (
                <p className="text-sm text-texto-suave">{t('pregunta.aciertoDudoso')}</p>
              )}
              {correccion.explicacion && (
                <div className="rounded-2xl bg-superficie-2 p-4 text-sm leading-relaxed">
                  {!desarrollo && <p className="mb-1 font-semibold">{t('pregunta.explicacion')}</p>}
                  <p className="whitespace-pre-line">{correccion.explicacion}</p>
                  {(correccion.fundamentos?.length ?? 0) > 0 && (
                    <p className="mt-2 text-texto-suave">
                      {t('pregunta.fundamento')}:{' '}
                      {correccion.fundamentos!.map((f, i) => (
                        <span key={i}>
                          {i > 0 && ' · '}
                          {esWeb(f.url) ? (
                            <a
                              href={f.url}
                              target="_blank"
                              rel="noopener noreferrer nofollow"
                              className="inline-flex items-center gap-1 font-semibold text-marca underline"
                            >
                              {f.texto}
                              <ExternalLink aria-hidden className="size-3.5" />
                              <span className="sr-only">{t('pregunta.abreNuevaVentana')}</span>
                            </a>
                          ) : (
                            f.texto
                          )}
                        </span>
                      ))}
                    </p>
                  )}
                </div>
              )}
              {correccion.nota && <p className="text-sm text-texto-suave">{correccion.nota}</p>}
              {alSiguiente && (
                <Boton onClick={alSiguiente} className="w-full sm:w-auto">
                  {t('pregunta.siguiente')}
                </Boton>
              )}
            </motion.div>
          ) : (
            <motion.div key="corregir" exit={reducido ? undefined : { opacity: 0 }} className="space-y-3">
              <div className="flex flex-wrap gap-3">
                <Boton
                  onClick={() => void enviar()}
                  disabled={(!desarrollo && elegida === null) || enviando}
                  tamano="lg"
                  className="w-full sm:w-auto"
                >
                  {desarrollo
                    ? t('pregunta.verOrientacion')
                    : elegida === null
                      ? t('pregunta.elige')
                      : t('pregunta.corregir')}
                </Boton>
                {!desarrollo && permiteDudar && (
                  <Boton
                    variante="secundario"
                    onClick={() => setDudosa((d) => !d)}
                    aria-pressed={dudosa}
                    title={t('pregunta.dudoAyuda')}
                    className={cn('w-full sm:w-auto', dudosa && 'border-acento bg-acento/15')}
                  >
                    <HelpCircle aria-hidden /> {t('pregunta.dudo')}
                  </Boton>
                )}
                {!desarrollo && (
                  <Boton variante="fantasma" onClick={() => void enviar(true)} disabled={enviando} className="w-full sm:w-auto">
                    {t('pregunta.dejarEnBlanco')}
                  </Boton>
                )}
              </div>
              {error && (
                <p role="alert" className="text-sm text-fallo">
                  {error}
                </p>
              )}
              {!desarrollo && (
                <p className="hidden text-xs text-texto-suave sm:block">
                  {t('pregunta.atajos', { n: opciones.length, letra: LETRAS[opciones.length - 1] })}
                </p>
              )}
            </motion.div>
          )}
        </AnimatePresence>
      </div>

      {(!!metadatos.dificultad || [metadatos.oposiciones, metadatos.temas, metadatos.categorias].some((l) => (l?.length ?? 0) > 0)) && (
        <div className="mt-5 border-t border-borde pt-3">
          <MetadatosPregunta metadatos={metadatos} />
        </div>
      )}

      <AnimatePresence>{acertada && !reducido && <Celebracion />}</AnimatePresence>
    </Tarjeta>
  )
}

/** Pequeña explosión de confeti al acertar (se omite con movimiento reducido). */
function Celebracion() {
  const piezas = Array.from({ length: 18 }, (_, i) => i)
  const colores = ['var(--acento)', 'var(--marca)', 'var(--acierto)']
  return (
    <div aria-hidden className="pointer-events-none absolute inset-0">
      {piezas.map((i) => {
        const angulo = (i / piezas.length) * Math.PI * 2
        return (
          <motion.span
            key={i}
            className="absolute left-1/2 top-1/2 size-2 rounded-sm"
            style={{ background: colores[i % colores.length] }}
            initial={{ x: 0, y: 0, opacity: 1, rotate: 0 }}
            animate={{ x: Math.cos(angulo) * 160, y: Math.sin(angulo) * 110 - 40, opacity: 0, rotate: 200 }}
            transition={{ duration: 0.9, ease: 'easeOut' }}
          />
        )
      })}
    </div>
  )
}
