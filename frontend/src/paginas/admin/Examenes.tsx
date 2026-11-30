import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, Plus, Save, Trash2 } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, BotonEliminar, Campo, Casilla, Entrada, ErrorOperacion, Guardado, Selector } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Examen = components['schemas']['ExamenOficialDto']
type PreguntaDeExamen = components['schemas']['PreguntaDeExamen']

/** Exámenes oficiales (también sin publicar) y alta de uno nuevo en una convocatoria. */
export function AdminExamenes() {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const [creando, setCreando] = useState(false)
  const lista = useQuery({
    queryKey: ['admin-examenes'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/examenes-oficiales')),
  })
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('admin.examenes.titulo')}>
        {!creando && (
          <Boton tamano="sm" onClick={() => setCreando(true)}>
            <Plus /> {t('admin.examenes.nuevo')}
          </Boton>
        )}
      </CabeceraAdmin>
      {creando && (
        <Tarjeta>
          <FormularioExamen alGuardar={(e) => void navegar(`/admin/examenes/${e.resumen?.id}`)} alCancelar={() => setCreando(false)} />
        </Tarjeta>
      )}
      {lista.isError && <ErrorOperacion error={lista.error} />}
      <ul className="space-y-2">
        {lista.data?.map((e) => (
          <li key={e.id}>
            <Link to={`/admin/examenes/${e.id}`} className="flex flex-wrap items-center gap-3 rounded-tarjeta border border-borde bg-superficie p-4 shadow-tarjeta hover:border-marca/50">
              <span className="min-w-0 flex-1">
                <span className="block font-semibold">{e.titulo}</span>
                <span className="block text-sm text-texto-suave">
                  {e.oposicionTitulo} · {e.convocatoriaTitulo}
                </span>
              </span>
              <span className="text-sm text-texto-suave">{t('examenes.numPreguntas', { count: e.numPreguntas ?? 0 })}</span>
              <Etiqueta className={e.publicado ? '' : 'bg-superficie-2'}>{e.publicado ? t('admin.examenes.publicado') : t('admin.examenes.borrador')}</Etiqueta>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  )
}

/** Datos, secciones y preguntas de un examen oficial. */
export function AdminExamen() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const examen = useQuery({
    queryKey: ['admin-examen', id],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/examenes-oficiales/{id}', { params: { path: { id } } })),
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/examenes-oficiales/{id}', { params: { path: { id }, query: { version: examen.data?.version } } })
      if (r.error) exigir(r)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['admin-examenes'] })
      navegar('/admin/examenes')
    },
  })
  if (examen.isPending) return <p aria-busy="true">{t('comun.cargando')}</p>
  if (examen.isError) return <ErrorOperacion error={examen.error} />
  const e = examen.data
  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <CabeceraAdmin titulo={e.resumen?.titulo ?? ''} volver="/admin/examenes">
        <Boton variante="secundario" tamano="sm" comoHijo>
          <Link to={`/examenes/oficiales/${id}`}>{t('admin.examenes.verPublico')}</Link>
        </Boton>
        <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />
      </CabeceraAdmin>
      <ErrorOperacion error={eliminar.error} />
      <p className="text-sm text-texto-suave">
        {e.resumen?.oposicionTitulo} · {e.resumen?.convocatoriaTitulo}
      </p>
      <Tarjeta>
        <FormularioExamen
          key={e.version}
          examen={e}
          alGuardar={(nuevo) => cliente.setQueryData(['admin-examen', id], nuevo)}
        />
      </Tarjeta>
      <Tarjeta>
        <PreguntasExamen examen={e} alGuardar={() => void cliente.invalidateQueries({ queryKey: ['admin-examen', id] })} />
      </Tarjeta>
    </div>
  )
}

interface SeccionEditable {
  titulo: string
  enunciado: string
  obligatorio: boolean
  /** Puntuación propia de la sección (vacía: la del examen). */
  acierto: string
  fallo: string
  blanco: string
  /** Nota mínima de la sección (vacía: no se exige por separado). */
  minima: string
}

const texto = (v: number | undefined) => (v === undefined || v === null ? '' : String(v))

function FormularioExamen({ examen, alGuardar, alCancelar }: { examen?: Examen; alGuardar: (e: Examen) => void; alCancelar?: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const r = examen?.resumen
  const [oposicionId, setOposicionId] = useState<number | null>(null)
  const [convocatoriaId, setConvocatoriaId] = useState<number | null>(null)
  const [titulo, setTitulo] = useState(r?.titulo ?? '')
  const [descripcion, setDescripcion] = useState(examen?.descripcion ?? '')
  const [fecha, setFecha] = useState(r?.fecha ?? '')
  const [duracion, setDuracion] = useState(r?.duracionMinutos ? String(r.duracionMinutos) : '')
  const [acierto, setAcierto] = useState(String(examen?.puntosAcierto ?? 1))
  const [fallo, setFallo] = useState(String(examen?.puntosFallo ?? 0.3333))
  const [blanco, setBlanco] = useState(String(examen?.puntosBlanco ?? 0))
  const [minima, setMinima] = useState(texto(examen?.notaMinima ?? undefined))
  const [supuestos, setSupuestos] = useState(examen?.supuestosAResolver ? String(examen.supuestosAResolver) : '1')
  const [barajar, setBarajar] = useState(examen?.barajarOpciones ?? false)
  const [cuestionario, setCuestionario] = useState(examen?.enlaceCuestionario ?? '')
  const [plantilla, setPlantilla] = useState(examen?.enlacePlantilla ?? '')
  const [publicado, setPublicado] = useState(r?.publicado ?? false)
  const [secciones, setSecciones] = useState<SeccionEditable[]>(
    (examen?.secciones ?? []).map((s) => ({
      titulo: s.titulo ?? '', enunciado: s.enunciado ?? '', obligatorio: s.obligatorio ?? true,
      acierto: texto(s.puntosAcierto), fallo: texto(s.puntosFallo), blanco: texto(s.puntosBlanco),
      minima: texto(s.notaMinima ?? undefined),
    })),
  )
  const [guardado, setGuardado] = useState(false)

  const oposiciones = useQuery({
    queryKey: ['admin-oposiciones', 'todas'],
    enabled: !examen,
    queryFn: async () => exigir(await api.GET('/api/v1/admin/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const convocatorias = useQuery({
    queryKey: ['admin-convocatorias', oposicionId],
    enabled: !examen && oposicionId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/admin/oposiciones/{id}/convocatorias', { params: { path: { id: oposicionId! } } })),
  })

  const guardar = useMutation({
    mutationFn: async () => {
      const n = (s: string) => (s.trim() === '' ? undefined : Number(s.replace(',', '.')))
      const cuerpo = {
        convocatoriaId: convocatoriaId ?? undefined,
        titulo: titulo.trim(),
        descripcion: descripcion.trim() || undefined,
        tipo: 'TEST',
        fecha: fecha || undefined,
        duracionMinutos: n(duracion),
        puntosAcierto: n(acierto) ?? 1,
        puntosFallo: n(fallo) ?? 0,
        puntosBlanco: n(blanco) ?? 0,
        notaMinima: n(minima),
        supuestosAResolver: secciones.some((s) => !s.obligatorio) ? n(supuestos) : undefined,
        barajarOpciones: barajar,
        enlaceCuestionario: cuestionario.trim() || undefined,
        enlacePlantilla: plantilla.trim() || undefined,
        publicado,
        secciones: secciones.map((s) => ({
          titulo: s.titulo.trim(), enunciado: s.enunciado.trim() || undefined, obligatorio: s.obligatorio,
          puntosAcierto: n(s.acierto), puntosFallo: n(s.fallo), puntosBlanco: n(s.blanco), notaMinima: n(s.minima),
        })),
        version: examen?.version,
      }
      return examen
        ? exigir(await api.PUT('/api/v1/admin/examenes-oficiales/{id}', { params: { path: { id: r!.id! } }, body: cuerpo }))
        : exigir(await api.POST('/api/v1/admin/examenes-oficiales', { body: cuerpo }))
    },
    onSuccess: (e) => {
      setGuardado(true)
      void cliente.invalidateQueries({ queryKey: ['admin-examenes'] })
      void cliente.invalidateQueries({ queryKey: ['examenes-oficiales'] })
      alGuardar(e)
    },
  })

  const fijarSeccion = (i: number, c: Partial<SeccionEditable>) => {
    setGuardado(false)
    setSecciones((l) => l.map((s, k) => (k === i ? { ...s, ...c } : s)))
  }

  return (
    <form
      className="space-y-4"
      onChange={() => setGuardado(false)}
      onSubmit={(ev: FormEvent) => {
        ev.preventDefault()
        guardar.mutate()
      }}
    >
      {!examen && (
        <div className="grid gap-3 sm:grid-cols-2">
          <Campo etiqueta={t('practicar.oposicion')}>
            <Selector required value={oposicionId ?? ''} onChange={(e) => { setOposicionId(e.target.value ? Number(e.target.value) : null); setConvocatoriaId(null) }}>
              <option value="">—</option>
              {oposiciones.data?.contenido?.map((o) => (
                <option key={o.id} value={o.id}>
                  {o.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
          <Campo etiqueta={t('admin.examenes.convocatoria')}>
            <Selector required value={convocatoriaId ?? ''} disabled={oposicionId === null} onChange={(e) => setConvocatoriaId(e.target.value ? Number(e.target.value) : null)}>
              <option value="">—</option>
              {convocatorias.data?.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
        </div>
      )}
      <div className="grid gap-3 sm:grid-cols-[1fr_10rem]">
        <Campo etiqueta={t('examenes.titulo_campo')}>
          <Entrada required maxLength={300} value={titulo} onChange={(e) => setTitulo(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('admin.examenes.fecha')}>
          <Entrada type="date" value={fecha} onChange={(e) => setFecha(e.target.value)} />
        </Campo>
      </div>
      <Campo etiqueta={t('examenes.descripcion')} ayuda={t('admin.examenes.descripcionAyuda')}>
        <AreaTexto rows={3} maxLength={10000} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
      </Campo>
      <div className="grid gap-3 sm:grid-cols-4">
        <Campo etiqueta={t('examenes.duracionMinutos')}>
          <Entrada type="number" min={1} value={duracion} onChange={(e) => setDuracion(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('examenes.puntosAcierto')}>
          <Entrada inputMode="decimal" required value={acierto} onChange={(e) => setAcierto(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('examenes.puntosFallo')}>
          <Entrada inputMode="decimal" required value={fallo} onChange={(e) => setFallo(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('examenes.puntosBlanco')}>
          <Entrada inputMode="decimal" required value={blanco} onChange={(e) => setBlanco(e.target.value)} />
        </Campo>
      </div>
      <Campo etiqueta={t('admin.examenes.notaMinima')} ayuda={t('admin.examenes.notaMinimaAyuda')} className="sm:w-80">
        <Entrada inputMode="decimal" value={minima} onChange={(e) => setMinima(e.target.value)} />
      </Campo>
      <div className="grid gap-3 sm:grid-cols-2">
        <Campo etiqueta={t('admin.examenes.enlaceCuestionario')}>
          <Entrada type="url" maxLength={500} value={cuestionario} onChange={(e) => setCuestionario(e.target.value)} />
        </Campo>
        <Campo etiqueta={t('admin.examenes.enlacePlantilla')}>
          <Entrada type="url" maxLength={500} value={plantilla} onChange={(e) => setPlantilla(e.target.value)} />
        </Campo>
      </div>

      <fieldset className="space-y-3">
        <legend className="font-bold">{t('examenes.partes')}</legend>
        <p className="text-xs text-texto-suave">{t('admin.examenes.seccionesAyuda')}</p>
        {secciones.map((s, i) => (
          <div key={i} className="space-y-2 rounded-2xl border border-borde p-3">
            <div className="flex flex-wrap items-end gap-2">
              <Campo etiqueta={t('admin.examenes.seccionN', { n: i + 1 })} className="min-w-0 flex-1">
                <Entrada required maxLength={200} value={s.titulo} onChange={(e) => fijarSeccion(i, { titulo: e.target.value })} />
              </Campo>
              <Casilla etiqueta={t('examenes.optativo')} checked={!s.obligatorio} onChange={(e) => fijarSeccion(i, { obligatorio: !e.target.checked })} />
              <Boton type="button" variante="fantasma" tamano="icono" aria-label={t('examenes.quitar')} onClick={() => setSecciones((l) => l.filter((_, k) => k !== i))}>
                <Trash2 />
              </Boton>
            </div>
            <Campo etiqueta={t('examenes.enunciado')} ayuda={t('admin.examenes.enunciadoAyuda')}>
              <AreaTexto rows={3} maxLength={20000} value={s.enunciado} onChange={(e) => fijarSeccion(i, { enunciado: e.target.value })} className="font-mono text-sm" />
            </Campo>
            <div className="grid gap-3 sm:grid-cols-4">
              <Campo etiqueta={t('examenes.puntosAcierto')} ayuda={t('admin.examenes.puntosSeccionAyuda')}>
                <Entrada inputMode="decimal" value={s.acierto} onChange={(e) => fijarSeccion(i, { acierto: e.target.value })} />
              </Campo>
              <Campo etiqueta={t('examenes.puntosFallo')}>
                <Entrada inputMode="decimal" value={s.fallo} onChange={(e) => fijarSeccion(i, { fallo: e.target.value })} />
              </Campo>
              <Campo etiqueta={t('examenes.puntosBlanco')}>
                <Entrada inputMode="decimal" value={s.blanco} onChange={(e) => fijarSeccion(i, { blanco: e.target.value })} />
              </Campo>
              <Campo etiqueta={t('admin.examenes.notaMinimaSeccion')} ayuda={t('admin.examenes.notaMinimaSeccionAyuda')}>
                <Entrada inputMode="decimal" value={s.minima} onChange={(e) => fijarSeccion(i, { minima: e.target.value })} />
              </Campo>
            </div>
          </div>
        ))}
        <div className="flex flex-wrap items-end gap-4">
          <Boton type="button" variante="secundario" tamano="sm" onClick={() => setSecciones((l) => [...l, { titulo: '', enunciado: '', obligatorio: true, acierto: '', fallo: '', blanco: '', minima: '' }])}>
            <Plus /> {t('admin.examenes.anadirSeccion')}
          </Boton>
          {secciones.some((s) => !s.obligatorio) && (
            <Campo etiqueta={t('admin.examenes.supuestosAResolver')} className="w-48">
              <Entrada type="number" min={1} value={supuestos} onChange={(e) => setSupuestos(e.target.value)} />
            </Campo>
          )}
        </div>
      </fieldset>

      <div className="flex flex-wrap gap-4">
        <Casilla etiqueta={t('admin.examenes.barajar')} checked={barajar} onChange={(e) => setBarajar(e.target.checked)} />
        <Casilla etiqueta={t('admin.examenes.publicar')} checked={publicado} onChange={(e) => setPublicado(e.target.checked)} />
      </div>
      <ErrorOperacion error={guardar.error} />
      <div className="flex flex-wrap items-center gap-3">
        <Boton type="submit" disabled={guardar.isPending}>
          <Save /> {t('formulario.guardar')}
        </Boton>
        {alCancelar && (
          <Boton type="button" variante="fantasma" onClick={alCancelar}>
            {t('formulario.cancelar')}
          </Boton>
        )}
        <Guardado visible={guardado} />
      </div>
    </form>
  )
}

interface FilaPregunta {
  preguntaId: number
  seccion: number | null
  numeroOriginal: string
  enunciado: string
}

function PreguntasExamen({ examen, alGuardar }: { examen: Examen; alGuardar: () => void }) {
  const { t } = useTranslation()
  const id = examen.resumen!.id!
  const preguntas = useQuery({
    queryKey: ['admin-examen-preguntas', id],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/examenes-oficiales/{id}/preguntas', { params: { path: { id } } })),
  })
  if (preguntas.isPending) return <p aria-busy="true">{t('comun.cargando')}</p>
  if (preguntas.isError) return <ErrorOperacion error={preguntas.error} />
  return <ListaEditable key={examen.version} examen={examen} iniciales={preguntas.data} alGuardar={alGuardar} />
}

function ListaEditable({ examen, iniciales, alGuardar }: { examen: Examen; iniciales: PreguntaDeExamen[]; alGuardar: () => void }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const id = examen.resumen!.id!
  const [filas, setFilas] = useState<FilaPregunta[]>(
    iniciales.map((p) => ({ preguntaId: p.preguntaId!, seccion: p.seccion ?? null, numeroOriginal: p.numeroOriginal ?? '', enunciado: p.enunciado ?? '' })),
  )
  const [nueva, setNueva] = useState('')
  const [guardado, setGuardado] = useState(false)
  const secciones = examen.secciones ?? []

  const guardar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.PUT('/api/v1/admin/examenes-oficiales/{id}/preguntas', {
          params: { path: { id } },
          body: {
            version: examen.version,
            preguntas: filas.map((f) => ({ preguntaId: f.preguntaId, seccion: f.seccion ?? undefined, numeroOriginal: f.numeroOriginal.trim() || undefined })),
          },
        }),
      ),
    onSuccess: (lista) => {
      setGuardado(true)
      cliente.setQueryData(['admin-examen-preguntas', id], lista)
      alGuardar()
    },
  })
  const fijar = (i: number, c: Partial<FilaPregunta>) => {
    setGuardado(false)
    setFilas((l) => l.map((f, k) => (k === i ? { ...f, ...c } : f)))
  }
  const mover = (i: number, d: -1 | 1) =>
    setFilas((l) => {
      const c = [...l]
      const [x] = c.splice(i, 1)
      c.splice(i + d, 0, x!)
      return c
    })

  return (
    <div className="space-y-3">
      <h2 className="text-xl font-bold">{t('admin.examenes.preguntas', { count: filas.length })}</h2>
      <p className="text-xs text-texto-suave">{t('admin.examenes.preguntasAyuda')}</p>
      <ol className="space-y-2">
        {filas.map((f, i) => (
          <li key={`${f.preguntaId}-${i}`} className="grid gap-2 rounded-xl border border-borde p-2 text-sm sm:grid-cols-[2.5rem_1fr_9rem_10rem_auto] sm:items-center">
            <span className="font-semibold text-texto-suave">{i + 1}.</span>
            <Link to={`/admin/preguntas/${f.preguntaId}`} className="line-clamp-2 hover:underline">
              {f.enunciado || t('examenes.preguntaNumero', { id: f.preguntaId })}
            </Link>
            <Selector aria-label={t('examenes.seccion')} value={f.seccion ?? ''} onChange={(e) => fijar(i, { seccion: e.target.value ? Number(e.target.value) : null })}>
              <option value="">—</option>
              {secciones.map((s) => (
                <option key={s.id} value={s.numero}>
                  {s.titulo}
                </option>
              ))}
            </Selector>
            <Entrada aria-label={t('admin.examenes.numeroOriginal')} maxLength={20} value={f.numeroOriginal} onChange={(e) => fijar(i, { numeroOriginal: e.target.value })} />
            <span className="flex">
              <Boton type="button" variante="fantasma" tamano="icono" className="size-8" aria-label={t('examenes.subir')} disabled={i === 0} onClick={() => mover(i, -1)}>
                <ArrowUp />
              </Boton>
              <Boton type="button" variante="fantasma" tamano="icono" className="size-8" aria-label={t('examenes.bajar')} disabled={i === filas.length - 1} onClick={() => mover(i, 1)}>
                <ArrowDown />
              </Boton>
              <Boton type="button" variante="fantasma" tamano="icono" className="size-8" aria-label={t('examenes.quitar')} onClick={() => setFilas((l) => l.filter((_, k) => k !== i))}>
                <Trash2 />
              </Boton>
            </span>
          </li>
        ))}
      </ol>
      <div className="flex flex-wrap items-end gap-2">
        <Campo etiqueta={t('examenes.anadirPorNumero')} className="w-48">
          <Entrada type="number" min={1} value={nueva} onChange={(e) => setNueva(e.target.value)} />
        </Campo>
        <Boton
          type="button"
          variante="secundario"
          tamano="sm"
          disabled={!nueva}
          onClick={() => {
            const n = Number(nueva)
            if (Number.isInteger(n) && n > 0) {
              setFilas((l) => [...l, { preguntaId: n, seccion: secciones.at(-1)?.numero ?? null, numeroOriginal: String(l.length + 1), enunciado: '' }])
            }
            setNueva('')
          }}
        >
          <Plus /> {t('examenes.anadir')}
        </Boton>
      </div>
      <ErrorOperacion error={guardar.error} />
      <div className="flex items-center gap-3">
        <Boton onClick={() => guardar.mutate()} disabled={guardar.isPending}>
          <Save /> {t('admin.examenes.guardarPreguntas')}
        </Boton>
        <Guardado visible={guardado} />
      </div>
    </div>
  )
}
