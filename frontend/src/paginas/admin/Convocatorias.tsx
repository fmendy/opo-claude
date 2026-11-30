import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ListChecks, Plus, Save, Trash2 } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { ListaSeleccion } from '@/componentes/ListaSeleccion'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, BotonEliminar, Campo, Casilla, Entrada, ErrorOperacion, Guardado, SelectorCatalogo } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'

type Convocatoria = components['schemas']['ConvocatoriaDto']

/** Convocatorias de una oposición: lista, alta, edición y temario numerado. */
export function Convocatorias({ oposicionId }: { oposicionId: number }) {
  const { t } = useTranslation()
  const [elegida, setElegida] = useState<number | 'nueva' | null>(null)
  const lista = useQuery({
    queryKey: ['admin-convocatorias', oposicionId],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/oposiciones/{id}/convocatorias', { params: { path: { id: oposicionId } } })),
  })

  if (elegida === 'nueva') {
    return <EditorConvocatoria oposicionId={oposicionId} cerrar={(id) => setElegida(id ?? null)} />
  }
  if (elegida !== null) return <CargarConvocatoria id={elegida} oposicionId={oposicionId} cerrar={() => setElegida(null)} />

  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-bold">{t('admin.pestanas.convocatorias')}</h2>
        <Boton tamano="sm" variante="secundario" onClick={() => setElegida('nueva')}>
          <Plus /> {t('admin.nuevaConvocatoria')}
        </Boton>
      </div>
      {(lista.data?.length ?? 0) === 0 && <p className="text-sm text-texto-suave">{t('admin.sinConvocatorias')}</p>}
      <ul className="divide-y divide-borde">
        {lista.data?.map((c) => (
          <li key={c.id}>
            <button type="button" onClick={() => setElegida(c.id!)} className="block w-full py-2 text-left hover:text-marca">
              <span className="font-semibold">{c.titulo}</span>
              <span className="block text-sm text-texto-suave">
                {c.fechaConvocatoria && new Date(c.fechaConvocatoria).toLocaleDateString('es-ES')}
                {c.plazasConvocadas != null && ` · ${t('admin.plazasN', { n: c.plazasConvocadas.toLocaleString('es-ES') })}`}
                {c.promocionInterna && ` · ${t('admin.promocionInterna')}`}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </Tarjeta>
  )
}

function CargarConvocatoria({ id, oposicionId, cerrar }: { id: number; oposicionId: number; cerrar: () => void }) {
  const convocatoria = useQuery({
    queryKey: ['admin-convocatoria', id],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/convocatorias/{id}', { params: { path: { id } } })),
  })
  if (!convocatoria.data) {
    return convocatoria.isError ? (
      <Tarjeta className="text-fallo">{convocatoria.error.message}</Tarjeta>
    ) : (
      <div aria-busy="true" className="h-80 animate-pulse rounded-tarjeta bg-superficie-2" />
    )
  }
  return (
    <>
      <EditorConvocatoria oposicionId={oposicionId} convocatoria={convocatoria.data} cerrar={cerrar} />
      <TemarioConvocatoria convocatoriaId={id} oposicionId={oposicionId} />
    </>
  )
}

interface Enlace {
  titulo: string
  url: string
  tipo: string
}
interface Dato {
  tipo: string
  valor: string
}
interface PuntoPrograma {
  bloque: string
  numero: string
  titulo: string
  temaIds: number[]
}

function EditorConvocatoria({
  oposicionId,
  convocatoria,
  cerrar,
}: {
  oposicionId: number
  convocatoria?: Convocatoria
  cerrar: (creada?: number) => void
}) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [titulo, setTitulo] = useState(convocatoria?.titulo ?? '')
  const [fecha, setFecha] = useState(convocatoria?.fechaConvocatoria ?? '')
  const [enlaceBoe, setEnlaceBoe] = useState(convocatoria?.enlaceBoe ?? '')
  const [plazas, setPlazas] = useState(convocatoria?.plazasConvocadas?.toString() ?? '')
  const [discapacidad, setDiscapacidad] = useState(convocatoria?.plazasDiscapacidad?.toString() ?? '')
  const [promocion, setPromocion] = useState(convocatoria?.promocionInterna ?? false)
  const [inicioSolicitud, setInicioSolicitud] = useState(convocatoria?.inicioSolicitud ?? '')
  const [finSolicitud, setFinSolicitud] = useState(convocatoria?.finSolicitud ?? '')
  const [enlaces, setEnlaces] = useState<Enlace[]>(
    (convocatoria?.enlaces ?? []).map((e) => ({ titulo: e.titulo ?? '', url: e.url ?? '', tipo: e.tipo ?? 'OTRO' })),
  )
  const [datos, setDatos] = useState<Dato[]>((convocatoria?.datos ?? []).map((d) => ({ tipo: d.tipo ?? 'OTRO', valor: d.valor ?? '' })))
  const [programa, setPrograma] = useState<PuntoPrograma[]>(
    (convocatoria?.programa ?? []).map((x) => ({ bloque: x.bloque ?? '', numero: x.numero, titulo: x.titulo, temaIds: x.temaIds ?? [] })),
  )
  const temario = useQuery({
    queryKey: ['admin-temas', oposicionId],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/oposiciones/{id}/temas', { params: { path: { id: oposicionId } } })),
  })
  const temasBase = (temario.data ?? []).map((x) => ({ id: x.id!, nombre: x.titulo ?? '' }))
  const [guardado, setGuardado] = useState(false)
  const numero = (v: string) => (v.trim() === '' ? undefined : Number(v))

  const guardar = useMutation({
    mutationFn: async () => {
      const body = {
        oposicionId,
        titulo: titulo.trim(),
        fechaConvocatoria: fecha || undefined,
        enlaceBoe: enlaceBoe.trim() || undefined,
        plazasConvocadas: numero(plazas),
        plazasDiscapacidad: numero(discapacidad),
        promocionInterna: promocion,
        inicioSolicitud: inicioSolicitud || undefined,
        finSolicitud: finSolicitud || undefined,
        enlaces: enlaces.filter((e) => e.titulo.trim() || e.url.trim()),
        datos: datos.filter((d) => d.valor.trim()),
        programa: programa
          .filter((x) => x.titulo.trim())
          .map((x) => ({ bloque: x.bloque.trim() || undefined, numero: x.numero.trim(), titulo: x.titulo.trim(), temaIds: x.temaIds })),
        version: convocatoria?.version,
      }
      return convocatoria
        ? exigir(await api.PUT('/api/v1/admin/convocatorias/{id}', { params: { path: { id: convocatoria.id! } }, body }))
        : exigir(await api.POST('/api/v1/admin/convocatorias', { body }))
    },
    onSuccess: (c) => {
      void cliente.invalidateQueries({ queryKey: ['admin-convocatorias', oposicionId] })
      cliente.setQueryData(['admin-convocatoria', c.id], c)
      setGuardado(true)
      if (!convocatoria) cerrar(c.id)
    },
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/admin/convocatorias/{id}', {
        params: { path: { id: convocatoria!.id! }, query: { version: convocatoria!.version } },
      })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['admin-convocatorias', oposicionId] })
      cerrar()
    },
  })

  function enviar(e: FormEvent) {
    e.preventDefault()
    setGuardado(false)
    guardar.mutate()
  }

  return (
    <Tarjeta>
      <form onSubmit={enviar} className="space-y-4">
        <h2 className="text-lg font-bold">{convocatoria ? t('admin.editarConvocatoria') : t('admin.nuevaConvocatoria')}</h2>
        <Campo etiqueta={t('admin.titulo')} ayuda={t('admin.ayudaTituloConvocatoria')}>
          <Entrada required maxLength={300} value={titulo} onChange={(e) => setTitulo(e.target.value)} />
        </Campo>
        <div className="grid gap-4 sm:grid-cols-3">
          <Campo etiqueta={t('admin.fecha')}>
            <Entrada type="date" value={fecha} onChange={(e) => setFecha(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('admin.plazas')}>
            <Entrada type="number" min={0} value={plazas} onChange={(e) => setPlazas(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('admin.plazasDiscapacidad')}>
            <Entrada type="number" min={0} value={discapacidad} onChange={(e) => setDiscapacidad(e.target.value)} />
          </Campo>
        </div>
        <Campo etiqueta={t('admin.enlaceBoe')}>
          <Entrada type="url" maxLength={500} placeholder="https://www.boe.es/…" value={enlaceBoe} onChange={(e) => setEnlaceBoe(e.target.value)} />
        </Campo>
        <div className="grid gap-4 sm:grid-cols-2">
          <Campo etiqueta={t('admin.inicioSolicitud')}>
            <Entrada type="date" value={inicioSolicitud} onChange={(e) => setInicioSolicitud(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('admin.finSolicitud')} ayuda={t('admin.plazoAyuda')}>
            <Entrada type="date" min={inicioSolicitud || undefined} value={finSolicitud} onChange={(e) => setFinSolicitud(e.target.value)} />
          </Campo>
        </div>
        <Casilla etiqueta={t('admin.promocionInterna')} checked={promocion} onChange={(e) => setPromocion(e.target.checked)} />

        <fieldset className="space-y-2">
          <legend className="text-sm font-semibold">{t('admin.enlaces')}</legend>
          {enlaces.map((e, i) => {
            const editar = (parcial: Partial<Enlace>) => setEnlaces(enlaces.map((x, j) => (j === i ? { ...x, ...parcial } : x)))
            return (
              <div key={i} className="grid gap-2 rounded-xl border border-borde p-2 sm:grid-cols-[1fr_1fr_9rem_auto]">
                <Entrada aria-label={t('admin.textoEnlace')} placeholder={t('admin.textoEnlace')} maxLength={200} value={e.titulo} onChange={(ev) => editar({ titulo: ev.target.value })} />
                <Entrada aria-label="URL" type="url" placeholder="https://…" maxLength={500} value={e.url} onChange={(ev) => editar({ url: ev.target.value })} />
                <SelectorCatalogo catalogo="tipo-enlace" aria-label={t('admin.tipo')} valor={e.tipo} cambiar={(tipo) => editar({ tipo })} />
                <QuitarFila alQuitar={() => setEnlaces(enlaces.filter((_, j) => j !== i))} />
              </div>
            )
          })}
          <Boton type="button" tamano="sm" variante="secundario" onClick={() => setEnlaces([...enlaces, { titulo: '', url: '', tipo: 'BOE' }])}>
            <Plus /> {t('admin.anadirEnlace')}
          </Boton>
        </fieldset>

        <fieldset className="space-y-2">
          <legend className="text-sm font-semibold">{t('admin.datos')}</legend>
          {datos.map((d, i) => {
            const editar = (parcial: Partial<Dato>) => setDatos(datos.map((x, j) => (j === i ? { ...x, ...parcial } : x)))
            return (
              <div key={i} className="grid gap-2 rounded-xl border border-borde p-2 sm:grid-cols-[13rem_1fr_auto]">
                <SelectorCatalogo catalogo="tipo-dato-convocatoria" aria-label={t('admin.tipo')} valor={d.tipo} cambiar={(tipo) => editar({ tipo })} />
                <AreaTexto aria-label={t('admin.valor')} rows={2} maxLength={5000} value={d.valor} onChange={(ev) => editar({ valor: ev.target.value })} />
                <QuitarFila alQuitar={() => setDatos(datos.filter((_, j) => j !== i))} />
              </div>
            )
          })}
          <Boton type="button" tamano="sm" variante="secundario" onClick={() => setDatos([...datos, { tipo: 'TITULACION', valor: '' }])}>
            <Plus /> {t('admin.anadirDato')}
          </Boton>
        </fieldset>

        <fieldset className="space-y-2">
          <legend className="text-sm font-semibold">{t('admin.programaOficial')}</legend>
          <p className="text-xs text-texto-suave">{t('admin.ayudaProgramaOficial')}</p>
          {programa.map((x, i) => {
            const editar = (parcial: Partial<PuntoPrograma>) => setPrograma(programa.map((y, j) => (j === i ? { ...y, ...parcial } : y)))
            return (
              <div key={i} className="grid gap-2 rounded-xl border border-borde p-2 sm:grid-cols-[5rem_minmax(0,1fr)_auto]">
                <Entrada aria-label={t('admin.numeroPrograma')} placeholder={t('admin.numeroPrograma')} maxLength={20} value={x.numero} onChange={(ev) => editar({ numero: ev.target.value })} />
                <div className="min-w-0 space-y-2">
                  <Entrada aria-label={t('admin.bloquePrograma')} placeholder={t('admin.bloquePrograma')} maxLength={300} value={x.bloque} onChange={(ev) => editar({ bloque: ev.target.value })} />
                  <AreaTexto aria-label={t('admin.tituloPrograma')} rows={2} maxLength={5000} value={x.titulo} onChange={(ev) => editar({ titulo: ev.target.value })} />
                  <ListaSeleccion
                    titulo={t('admin.temasQueLoCubren')}
                    textoVacio={t('admin.ningunTema')}
                    elementos={temasBase}
                    elegidos={x.temaIds}
                    cambiar={(temaIds) => editar({ temaIds })}
                  />
                </div>
                <QuitarFila alQuitar={() => setPrograma(programa.filter((_, j) => j !== i))} />
              </div>
            )
          })}
          <Boton
            type="button"
            tamano="sm"
            variante="secundario"
            onClick={() =>
              setPrograma([...programa, { bloque: programa.at(-1)?.bloque ?? '', numero: String(programa.length + 1), titulo: '', temaIds: [] }])
            }
          >
            <Plus /> {t('admin.anadirTemaPrograma')}
          </Boton>
        </fieldset>

        <ErrorOperacion error={guardar.error ?? eliminar.error} />
        <div className="flex flex-wrap items-center gap-2">
          <Boton type="submit" disabled={guardar.isPending || !titulo.trim()}>
            <Save /> {convocatoria ? t('formulario.guardar') : t('admin.crear')}
          </Boton>
          <Boton type="button" variante="fantasma" onClick={() => cerrar()}>
            {t('admin.volverLista')}
          </Boton>
          {convocatoria && <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />}
          <Guardado visible={guardado} />
        </div>
      </form>
    </Tarjeta>
  )
}

function QuitarFila({ alQuitar }: { alQuitar: () => void }) {
  const { t } = useTranslation()
  return (
    <button type="button" onClick={alQuitar} aria-label={t('admin.quitarFila')} className="self-center rounded-lg p-1.5 text-texto-suave hover:bg-superficie-2">
      <Trash2 className="size-4" />
    </button>
  )
}

/** Qué temas del temario base entran en la convocatoria y con qué número. */
function TemarioConvocatoria({ convocatoriaId, oposicionId }: { convocatoriaId: number; oposicionId: number }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const base = useQuery({
    queryKey: ['admin-temas', oposicionId],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/oposiciones/{id}/temas', { params: { path: { id: oposicionId } } })),
  })
  const actual = useQuery({
    queryKey: ['admin-temario-convocatoria', convocatoriaId],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/convocatorias/{id}/temas', { params: { path: { id: convocatoriaId } } })),
  })
  const [numeros, setNumeros] = useState<Record<number, string> | null>(null)
  const [guardado, setGuardado] = useState(false)
  const valores: Record<number, string> =
    numeros ?? Object.fromEntries((actual.data ?? []).map((x) => [x.temaId!, String(x.numero)]))

  const guardar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.PUT('/api/v1/admin/convocatorias/{id}/temas', {
          params: { path: { id: convocatoriaId } },
          body: {
            temas: Object.entries(valores)
              .filter(([, n]) => n.trim() !== '')
              .map(([temaId, n]) => ({ temaId: Number(temaId), numero: Number(n) })),
          },
        }),
      ),
    onSuccess: (r) => {
      cliente.setQueryData(['admin-temario-convocatoria', convocatoriaId], r)
      setNumeros(null)
      setGuardado(true)
    },
  })
  const cambiar = (id: number, n: string) => {
    setGuardado(false)
    setNumeros({ ...valores, [id]: n })
  }

  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-bold">{t('admin.temarioConvocatoria')}</h2>
        <Boton
          type="button"
          tamano="sm"
          variante="secundario"
          onClick={() => {
            setGuardado(false)
            setNumeros(Object.fromEntries((base.data ?? []).map((x, i) => [x.id!, String(i + 1)])))
          }}
        >
          <ListChecks /> {t('admin.todoElTemario')}
        </Boton>
      </div>
      <p className="text-xs text-texto-suave">{t('admin.ayudaTemarioConvocatoria')}</p>
      <ol className="max-h-96 divide-y divide-borde overflow-y-auto">
        {base.data?.map((tm) => (
          <li key={tm.id} className="flex items-center gap-3 py-1.5 text-sm">
            <Entrada
              type="number"
              min={1}
              className="w-20 shrink-0"
              aria-label={t('admin.numeroEnConvocatoria', { titulo: tm.titulo })}
              value={valores[tm.id!] ?? ''}
              onChange={(e) => cambiar(tm.id!, e.target.value)}
            />
            <span className={valores[tm.id!] ? '' : 'text-texto-suave'}>{tm.titulo}</span>
          </li>
        ))}
      </ol>
      <ErrorOperacion error={guardar.error} />
      <div className="flex items-center gap-3">
        <Boton type="button" disabled={guardar.isPending || numeros === null} onClick={() => guardar.mutate()}>
          <Save /> {t('admin.guardarTemario')}
        </Boton>
        <Guardado visible={guardado} />
      </div>
    </Tarjeta>
  )
}
