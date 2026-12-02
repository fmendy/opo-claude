import { useMutation, useQuery } from '@tanstack/react-query'
import { Shuffle } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { CamposPuntuacion } from '@/componentes/examen/CamposPuntuacion'
import { EditorReglas } from '@/componentes/examen/EditorReglas'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { numero, puntuacionPorDefecto, type Puntuacion } from '@/lib/examenes'
import { aPeticion, ORIGENES_PERSONALES, reglaVacia, type OrigenPersonal, type ReglaEditable } from '@/lib/reglas'
import { cn } from '@/lib/utils'

/** Examen aleatorio por reglas (plan §7.2): se genera y se empieza en el acto; puede guardarse como plantilla. */
export function Generador() {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const [parametros] = useSearchParams()
  const desdeUrl = parametros.get('origen') as OrigenPersonal | null
  // «Por reglas» o con las preguntas propias del usuario (falladas, dudosas, temas flojos)
  const [personal, setPersonal] = useState<OrigenPersonal | null>(desdeUrl && ORIGENES_PERSONALES.includes(desdeUrl) ? desdeUrl : null)
  const [oposicionPersonal, setOposicionPersonal] = useState<number | null>(null)
  const [numPersonal, setNumPersonal] = useState('30')
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const [titulo, setTitulo] = useState('')
  const [reglas, setReglas] = useState<ReglaEditable[]>([reglaVacia()])
  const [puntuacion, setPuntuacion] = useState<Puntuacion>(puntuacionPorDefecto)
  const [modo, setModo] = useState<'ESTUDIO' | 'SIMULACRO'>('ESTUDIO')
  const [guardar, setGuardar] = useState(false)
  const [publica, setPublica] = useState(false)
  const peticiones = personal
    ? [{ personal, oposicionId: oposicionPersonal ?? undefined, numPreguntas: Number(numPersonal) }]
    : reglas.map(aPeticion)
  const completas = peticiones.every((r) => r !== null && Number.isFinite(r.numPreguntas) && (r.numPreguntas ?? 0) > 0)

  const generar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/examenes/aleatorio', {
          body: {
            titulo: titulo.trim() || (personal ? t(`examenes.personal.titulo_${personal}`) : undefined),
            reglas: peticiones.filter((r) => r !== null),
            duracionMinutos: numero(puntuacion.duracionMinutos),
            puntosAcierto: numero(puntuacion.puntosAcierto),
            puntosFallo: numero(puntuacion.puntosFallo),
            puntosBlanco: numero(puntuacion.puntosBlanco),
            modo,
            guardarComoPlantilla: guardar && !personal,
            visibilidad: publica ? 'PUBLICA' : 'PRIVADA',
          },
        }),
      ),
    onSuccess: (i) => navegar(`/examenes/intentos/${i.id}`),
  })

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="text-3xl font-extrabold">{t('examenes.crearAleatorio')}</h1>
        <p className="text-texto-suave">{t('examenes.generadorAyuda')}</p>
      </div>
      <form
        className="space-y-6"
        onSubmit={(e) => {
          e.preventDefault()
          generar.mutate()
        }}
      >
        <Tarjeta className="space-y-5">
          <Campo etiqueta={t('examenes.tituloOpcional')}>
            <Entrada maxLength={300} value={titulo} onChange={(e) => setTitulo(e.target.value)} placeholder={t('examenes.examenAleatorio')} />
          </Campo>
          <div role="group" aria-label={t('examenes.personal.origen')} className="flex flex-wrap gap-2">
            {([null, ...ORIGENES_PERSONALES] as (OrigenPersonal | null)[]).map((o) => (
              <button
                key={o ?? 'REGLAS'}
                type="button"
                aria-pressed={personal === o}
                onClick={() => setPersonal(o)}
                className={cn(
                  'rounded-full border px-3 py-1 text-sm font-semibold',
                  personal === o ? 'border-marca bg-marca-suave' : 'border-borde text-texto-suave',
                )}
              >
                {t(`examenes.personal.${o ?? 'REGLAS'}`)}
              </button>
            ))}
          </div>
          {personal ? (
            <div className="space-y-3">
              <p className="text-sm text-texto-suave">{t(`examenes.personal.ayuda_${personal}`)}</p>
              <div className="grid gap-3 sm:grid-cols-2">
                <Campo etiqueta={t('practicar.oposicion')}>
                  <Selector value={oposicionPersonal ?? ''} onChange={(e) => setOposicionPersonal(e.target.value ? Number(e.target.value) : null)}>
                    <option value="">{t('practicar.todas')}</option>
                    {oposiciones.data?.contenido?.map((o) => (
                      <option key={o.id} value={o.id}>
                        {o.titulo}
                      </option>
                    ))}
                  </Selector>
                </Campo>
                <Campo etiqueta={t('examenes.personal.cuantas')} ayuda={t('examenes.personal.cuantasAyuda')}>
                  <Entrada type="number" min={1} max={200} value={numPersonal} onChange={(e) => setNumPersonal(e.target.value)} />
                </Campo>
              </div>
            </div>
          ) : (
            <EditorReglas reglas={reglas} cambiar={setReglas} />
          )}
        </Tarjeta>
        <Tarjeta className="space-y-5">
          <CamposPuntuacion valor={puntuacion} cambiar={setPuntuacion} />
          <Campo etiqueta={t('examenes.modo')}>
            <Selector value={modo} onChange={(e) => setModo(e.target.value as 'ESTUDIO' | 'SIMULACRO')}>
              <option value="ESTUDIO">{t('examenes.modoEstudio')}</option>
              <option value="SIMULACRO">{t('examenes.modoSimulacro')}</option>
            </Selector>
          </Campo>
          <div className={cn('space-y-2 text-sm', personal && 'hidden')}>
            <label className="flex items-center gap-2 font-semibold">
              <input type="checkbox" className="size-5" checked={guardar} onChange={(e) => setGuardar(e.target.checked)} />
              {t('examenes.guardarReglas')}
            </label>
            {guardar && (
              <label className="ml-7 flex items-center gap-2">
                <input type="checkbox" className="size-5" checked={publica} onChange={(e) => setPublica(e.target.checked)} />
                {t('examenes.hacerPublica')}
              </label>
            )}
          </div>
        </Tarjeta>
        <ErrorOperacion error={generar.error} />
        <Boton type="submit" tamano="lg" disabled={!completas || generar.isPending}>
          <Shuffle /> {t('examenes.generarYEmpezar')}
        </Boton>
      </form>
    </div>
  )
}
