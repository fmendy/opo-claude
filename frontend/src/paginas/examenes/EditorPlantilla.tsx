import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { BuscadorPreguntas } from '@/componentes/examen/BuscadorPreguntas'
import { CamposPuntuacion } from '@/componentes/examen/CamposPuntuacion'
import { EditorReglas } from '@/componentes/examen/EditorReglas'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, Campo, Entrada, ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { numero, puntuacionPorDefecto, type Plantilla, type Puntuacion } from '@/lib/examenes'
import { aPeticion, deRegla, reglaVacia, type ReglaEditable } from '@/lib/reglas'

/** Crear o editar una plantilla propia: fija (lista de preguntas) o aleatoria (reglas). */
export function EditorPlantilla() {
  const { t } = useTranslation()
  const { id } = useParams()
  const plantillaId = id ? Number(id) : null
  const plantilla = useQuery({
    queryKey: ['plantilla', plantillaId],
    enabled: plantillaId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/plantillas/{id}', { params: { path: { id: plantillaId! } } })),
  })
  if (plantillaId !== null) {
    if (plantilla.isPending) return <p aria-busy="true">{t('comun.cargando')}</p>
    if (plantilla.isError) return <ErrorOperacion error={plantilla.error} />
  }
  return <Formulario key={plantillaId ?? 'nueva'} plantilla={plantilla.data ?? null} />
}

interface FijaEditable {
  preguntaId: number
  enunciado: string
  disponible: boolean
}

function Formulario({ plantilla }: { plantilla: Plantilla | null }) {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const r = plantilla?.resumen
  const [titulo, setTitulo] = useState(r?.titulo ?? '')
  const [descripcion, setDescripcion] = useState(plantilla?.descripcion ?? '')
  const [publica, setPublica] = useState(r?.visibilidad === 'PUBLICA')
  const [aleatoria, setAleatoria] = useState(r?.aleatoria ?? true)
  const [reglas, setReglas] = useState<ReglaEditable[]>(plantilla?.reglas?.length ? plantilla.reglas.map(deRegla) : [reglaVacia()])
  const [fijas, setFijas] = useState<FijaEditable[]>(
    (plantilla?.preguntas ?? []).map((p) => ({ preguntaId: p.preguntaId!, enunciado: p.enunciado ?? '', disponible: p.disponible ?? true })),
  )
  const [nuevaId, setNuevaId] = useState('')
  const [puntuacion, setPuntuacion] = useState<Puntuacion>(
    plantilla
      ? {
          duracionMinutos: r?.duracionMinutos ? String(r.duracionMinutos) : '',
          puntosAcierto: String(plantilla.puntosAcierto ?? 1),
          puntosFallo: String(plantilla.puntosFallo ?? 0),
          puntosBlanco: String(plantilla.puntosBlanco ?? 0),
        }
      : puntuacionPorDefecto,
  )

  const guardar = useMutation({
    mutationFn: async () => {
      const cuerpo = {
        titulo: titulo.trim(),
        descripcion: descripcion.trim() || undefined,
        visibilidad: publica ? 'PUBLICA' : 'PRIVADA',
        aleatoria,
        reglas: aleatoria ? reglas.map(aPeticion).filter((x) => x !== null) : undefined,
        preguntaIds: aleatoria ? undefined : fijas.map((f) => f.preguntaId),
        duracionMinutos: numero(puntuacion.duracionMinutos),
        puntosAcierto: numero(puntuacion.puntosAcierto),
        puntosFallo: numero(puntuacion.puntosFallo),
        puntosBlanco: numero(puntuacion.puntosBlanco),
        version: plantilla?.version,
      }
      return plantilla
        ? exigir(await api.PUT('/api/v1/plantillas/{id}', { params: { path: { id: r!.id! } }, body: cuerpo }))
        : exigir(await api.POST('/api/v1/plantillas', { body: cuerpo }))
    },
    onSuccess: (p) => {
      void cliente.invalidateQueries({ queryKey: ['plantillas'] })
      cliente.setQueryData(['plantilla', p.resumen?.id], p)
      navegar(`/examenes/plantillas/${p.resumen?.id}`)
    },
  })

  const mover = (i: number, d: -1 | 1) =>
    setFijas((l) => {
      const c = [...l]
      const [x] = c.splice(i, 1)
      c.splice(i + d, 0, x!)
      return c
    })

  const anadir = () => {
    const n = Number(nuevaId)
    if (Number.isInteger(n) && n > 0 && !fijas.some((f) => f.preguntaId === n)) {
      setFijas((l) => [...l, { preguntaId: n, enunciado: t('examenes.preguntaNumero', { id: n }), disponible: true }])
    }
    setNuevaId('')
  }

  return (
    <form
      className="mx-auto max-w-3xl space-y-6"
      onSubmit={(e) => {
        e.preventDefault()
        guardar.mutate()
      }}
    >
      <h1 className="text-3xl font-extrabold">{plantilla ? t('examenes.editarPlantilla') : t('examenes.nuevaPlantilla')}</h1>
      <Tarjeta className="space-y-4">
        <Campo etiqueta={t('examenes.titulo_campo')}>
          <Entrada required maxLength={300} value={titulo} onChange={(e) => setTitulo(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('examenes.descripcion')}>
          <AreaTexto rows={3} maxLength={10000} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
        </Campo>
        <label className="flex items-center gap-2 text-sm font-semibold">
          <input type="checkbox" className="size-5" checked={publica} onChange={(e) => setPublica(e.target.checked)} />
          {t('examenes.hacerPublica')}
        </label>
        <p className="-mt-2 ml-7 text-xs text-texto-suave">{t('examenes.publicaAyuda')}</p>
      </Tarjeta>

      <Tarjeta className="space-y-4">
        <fieldset className="flex flex-wrap gap-4 text-sm font-semibold">
          <legend className="mb-2 font-bold">{t('examenes.tipoPlantilla')}</legend>
          <label className="flex items-center gap-2">
            <input type="radio" name="tipo" checked={aleatoria} onChange={() => setAleatoria(true)} className="size-5" />
            {t('examenes.aleatoriaExplicada')}
          </label>
          <label className="flex items-center gap-2">
            <input type="radio" name="tipo" checked={!aleatoria} onChange={() => setAleatoria(false)} className="size-5" />
            {t('examenes.fijaExplicada')}
          </label>
        </fieldset>
        {aleatoria ? (
          <EditorReglas reglas={reglas} cambiar={setReglas} />
        ) : (
          <div className="space-y-3">
            <p className="text-sm text-texto-suave">{t('examenes.fijaAyuda')}</p>
            <ol className="space-y-2">
              {fijas.map((f, i) => (
                <li key={f.preguntaId} className="flex items-start gap-2 rounded-xl border border-borde p-2 text-sm">
                  <span className="w-7 shrink-0 pt-1 text-right font-semibold text-texto-suave">{i + 1}.</span>
                  <span className={f.disponible ? 'flex-1 pt-1' : 'flex-1 pt-1 text-texto-suave line-through'}>{f.enunciado}</span>
                  <Boton type="button" variante="fantasma" tamano="icono" className="size-8" aria-label={t('examenes.subir')} disabled={i === 0} onClick={() => mover(i, -1)}>
                    <ArrowUp />
                  </Boton>
                  <Boton type="button" variante="fantasma" tamano="icono" className="size-8" aria-label={t('examenes.bajar')} disabled={i === fijas.length - 1} onClick={() => mover(i, 1)}>
                    <ArrowDown />
                  </Boton>
                  <Boton type="button" variante="fantasma" tamano="icono" className="size-8" aria-label={t('examenes.quitar')} onClick={() => setFijas((l) => l.filter((x) => x.preguntaId !== f.preguntaId))}>
                    <Trash2 />
                  </Boton>
                </li>
              ))}
            </ol>
            <BuscadorPreguntas
              soloPublicas={publica}
              excluir={fijas.map((f) => f.preguntaId)}
              anadir={(p) => setFijas((l) => [...l, { preguntaId: p.id, enunciado: p.enunciado, disponible: true }])}
            />
            <div className="flex flex-wrap items-end gap-2">
              <Campo etiqueta={t('examenes.anadirPorNumero')} className="w-48">
                <Entrada type="number" min={1} value={nuevaId} onChange={(e) => setNuevaId(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); anadir() } }} />
              </Campo>
              <Boton type="button" variante="secundario" tamano="sm" onClick={anadir} disabled={!nuevaId}>
                <Plus /> {t('examenes.anadir')}
              </Boton>
            </div>
          </div>
        )}
      </Tarjeta>

      <Tarjeta>
        <CamposPuntuacion valor={puntuacion} cambiar={setPuntuacion} />
      </Tarjeta>

      <ErrorOperacion error={guardar.error} />
      <div className="flex gap-2">
        <Boton type="submit" disabled={guardar.isPending || !titulo.trim() || (!aleatoria && fijas.length === 0)}>
          {t('formulario.guardar')}
        </Boton>
        <Boton type="button" variante="fantasma" onClick={() => navegar(-1)}>
          {t('formulario.cancelar')}
        </Boton>
      </div>
    </form>
  )
}
