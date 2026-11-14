import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, ArrowLeft, Eye, EyeOff, History, Plus, Save, Trash2 } from 'lucide-react'
import { type FormEvent, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { SelectorNorma } from '@/componentes/editor/SelectorNorma'
import { SelectorTemas } from '@/componentes/editor/SelectorTemas'
import { Boton } from '@/componentes/ui/boton'
import {
  AreaTexto,
  BotonEliminar,
  Campo,
  Casilla,
  Entrada,
  ErrorOperacion,
  Guardado,
  Selector,
  SelectorCatalogo,
} from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { tieneRol, useSesion } from '@/auth/sesion'
import { useMisEmpresas } from '@/lib/empresas'
import { cn } from '@/lib/utils'
import { AvisoSimilares } from '@/componentes/editor/AvisoSimilares'
import { FichaRespuestas } from '@/paginas/admin/FichaRespuestas'
import {
  aPeticion,
  categoriaAdmitida,
  desdeDetalle,
  type Fundamento,
  type FormularioPregunta,
  formularioVacio,
  MAX_OPCIONES,
  MIN_OPCIONES,
  type Opcion,
  problemas,
} from './formularioPregunta'

type Detalle = components['schemas']['PreguntaDetalle']

/** Crear o editar una pregunta (la propia o, para administradores, cualquiera). */
export function EditorPregunta() {
  const { id } = useParams()
  const ubicacion = useLocation()
  const base = ubicacion.pathname.startsWith('/admin') ? '/admin/preguntas' : '/mis-preguntas'
  const nueva = id === undefined || id === 'nueva'
  const preguntaId = nueva ? null : Number(id)
  const empresaInicial = Number(useSearchParams()[0].get('empresa')) || null
  const detalle = useQuery({
    queryKey: ['pregunta', preguntaId],
    enabled: preguntaId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/preguntas/{id}', { params: { path: { id: preguntaId! } } })),
  })
  if (preguntaId !== null && !detalle.data) {
    return detalle.isError ? (
      <Tarjeta className="mx-auto max-w-3xl text-fallo">{detalle.error.message}</Tarjeta>
    ) : (
      <div aria-busy="true" className="mx-auto h-96 max-w-3xl animate-pulse rounded-tarjeta bg-superficie-2" />
    )
  }
  // La clave reinicia el formulario solo al cambiar de pregunta (no al guardar)
  return <Formulario key={String(preguntaId)} base={base} detalle={detalle.data} empresaInicial={empresaInicial} />
}

function Formulario({ base, detalle, empresaInicial }: { base: string; detalle?: Detalle; empresaInicial: number | null }) {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const [f, setF] = useState<FormularioPregunta>(() => (detalle ? desdeDetalle(detalle) : formularioVacio(empresaInicial)))
  const [intentado, setIntentado] = useState(false)
  const [guardado, setGuardado] = useState(false)
  const errores = problemas(f, t)
  const cambiar = (parcial: Partial<FormularioPregunta>) => {
    setF((x) => ({ ...x, ...parcial }))
    setGuardado(false)
  }

  const categorias = useQuery({ queryKey: ['categorias'], queryFn: async () => exigir(await api.GET('/api/v1/categorias')) })
  const empresas = useMisEmpresas()
  const usuario = useSesion((s) => s.usuario)
  const verificadas = (empresas.data ?? []).filter((e) => e.estado === 'VERIFICADA')
  // Una pregunta pública solo admite categorías globales; una solo de empresa, también las suyas
  const categoriasValidas = (categorias.data ?? []).filter((c) => categoriaAdmitida(c, f))
  const nombreEmpresa = (empresas.data ?? []).find((e) => e.id === f.empresaId)?.nombre
  const visibilidad = useMutation({
    mutationFn: async (nueva: 'PUBLICA' | 'EMPRESA') =>
      exigir(await api.POST('/api/v1/preguntas/{id}/visibilidad', { params: { path: { id: detalle!.id! } }, body: { visibilidad: nueva } })),
    onSuccess: (d) => {
      cambiar({ visibilidad: d.visibilidad === 'EMPRESA' ? 'EMPRESA' : 'PUBLICA' })
      void cliente.invalidateQueries({ queryKey: ['pregunta', detalle!.id] })
    },
  })

  const guardar = useMutation({
    mutationFn: async () =>
      detalle
        ? exigir(await api.PUT('/api/v1/preguntas/{id}', { params: { path: { id: detalle.id! } }, body: aPeticion(f, detalle.version) }))
        : exigir(await api.POST('/api/v1/preguntas', { body: aPeticion(f) })),
    onSuccess: (d) => {
      cliente.setQueryData(['pregunta', d.id], d)
      void cliente.invalidateQueries({ queryKey: ['mis-preguntas'] })
      void cliente.invalidateQueries({ queryKey: ['admin-preguntas'] })
      setGuardado(true)
      if (!detalle) void navegar(`${base}/${d.id}`, { replace: true })
    },
  })

  function enviar(e: FormEvent) {
    e.preventDefault()
    setIntentado(true)
    if (errores.length === 0) guardar.mutate()
  }

  const opciones = f.opciones
  // Referencia estable para el aviso de parecidas (solo cambia si cambian los textos)
  const claveOpciones = f.tipo === 'TEST' ? opciones.map((o) => o.texto).join('\n') : ''
  const textosOpciones = useMemo(() => (claveOpciones ? claveOpciones.split('\n') : []), [claveOpciones])
  const editarOpcion = (i: number, parcial: Partial<Opcion>) =>
    cambiar({ opciones: opciones.map((o, j) => (j === i ? { ...o, ...parcial } : parcial.correcta ? { ...o, correcta: false } : o)) })

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Link to={base} className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft className="size-4" /> {base === '/admin/preguntas' ? t('editor.volverAdmin') : t('editor.volver')}
      </Link>
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-3xl font-extrabold">{detalle ? t('editor.editar') : t('editor.nueva')}</h1>
        {detalle && (
          <>
            <Etiqueta>{t(`editor.estados.${detalle.estado}`, { defaultValue: detalle.estado })}</Etiqueta>
            <span className="text-sm text-texto-suave">{t('editor.version', { n: detalle.numeroVersion })}</span>
          </>
        )}
      </div>

      {detalle?.revisionVigencia && <AvisoVigencia preguntaId={detalle.id!} />}
      {detalle && <EstadoObsoleta preguntaId={detalle.id!} obsoleta={detalle.obsoleta === true} motivo={detalle.motivoObsoleta ?? null} />}

      {(detalle?.avisos?.length ?? 0) > 0 && (
        <Tarjeta className="space-y-1 border-acento bg-superficie-2 p-4 sm:p-4">
          {detalle!.avisos!.map((a) => (
            <p key={a} className="flex gap-2 text-sm">
              <AlertTriangle aria-hidden className="mt-0.5 size-4 shrink-0 text-acento" /> {a}
            </p>
          ))}
        </Tarjeta>
      )}

      <form onSubmit={enviar} className="space-y-4" noValidate>
        <Tarjeta className="space-y-4">
          {!detalle && (
            <fieldset className="flex flex-wrap gap-4">
              <legend className="mb-1 text-sm font-semibold">{t('editor.tipo')}</legend>
              {(['TEST', 'DESARROLLO'] as const).map((tipo) => (
                <label key={tipo} className="inline-flex items-center gap-2 text-sm">
                  <input type="radio" name="tipo" checked={f.tipo === tipo} onChange={() => cambiar({ tipo })} className="size-4 accent-[var(--marca)]" />
                  {t(`editor.tipos.${tipo}`)}
                </label>
              ))}
            </fieldset>
          )}
          <Campo etiqueta={t('editor.enunciado')} ayuda={t('editor.ayudaMarkdown')}>
            <AreaTexto rows={3} maxLength={4000} value={f.enunciado} onChange={(e) => cambiar({ enunciado: e.target.value })} />
          </Campo>
          <AvisoSimilares enunciado={f.enunciado} opciones={textosOpciones} excluirId={detalle?.id} base={base} />

          {f.tipo === 'TEST' && (
            <fieldset className="space-y-2">
              <legend className="text-sm font-semibold">{t('editor.opciones')}</legend>
              <p className="text-xs text-texto-suave">{t('editor.ayudaOpciones')}</p>
              {opciones.map((o, i) => (
                <div key={i} className={cn('flex flex-wrap items-center gap-2 rounded-xl border p-2', o.correcta ? 'border-acierto' : 'border-borde')}>
                  <input
                    type="radio"
                    name="correcta"
                    checked={o.correcta}
                    onChange={() => editarOpcion(i, { correcta: true })}
                    aria-label={t('editor.marcarCorrecta', { n: i + 1 })}
                    className="size-5 accent-[var(--acierto)]"
                  />
                  <Entrada
                    className="min-w-0 flex-1 basis-48"
                    maxLength={1000}
                    value={o.texto}
                    aria-label={t('editor.textoOpcion', { n: i + 1 })}
                    onChange={(e) => editarOpcion(i, { texto: e.target.value })}
                  />
                  <Casilla etiqueta={t('editor.alFinal')} checked={o.posicionFija} onChange={(e) => editarOpcion(i, { posicionFija: e.target.checked })} />
                  <button
                    type="button"
                    disabled={opciones.length <= MIN_OPCIONES}
                    onClick={() => {
                      const resto = opciones.filter((_, j) => j !== i)
                      if (o.correcta && resto[0]) resto[0] = { ...resto[0], correcta: true }
                      cambiar({ opciones: resto })
                    }}
                    aria-label={t('editor.quitarOpcion', { n: i + 1 })}
                    className="rounded-lg p-1.5 text-texto-suave hover:bg-superficie-2 disabled:opacity-30"
                  >
                    <Trash2 className="size-4" />
                  </button>
                </div>
              ))}
              {opciones.length < MAX_OPCIONES && (
                <Boton type="button" variante="secundario" tamano="sm" onClick={() => cambiar({ opciones: [...opciones, { texto: '', correcta: false, posicionFija: false }] })}>
                  <Plus /> {t('editor.anadirOpcion')}
                </Boton>
              )}
            </fieldset>
          )}

          <Campo etiqueta={f.tipo === 'TEST' ? t('editor.explicacion') : t('editor.orientacion')}>
            <AreaTexto rows={4} maxLength={8000} value={f.explicacion} onChange={(e) => cambiar({ explicacion: e.target.value })} />
          </Campo>
        </Tarjeta>

        {!detalle && verificadas.length > 0 && (
          <Tarjeta className="space-y-2">
            <Campo etiqueta={t('editor.destino')} ayuda={t('editor.ayudaDestino')}>
              <Selector
                value={f.empresaId === null ? '' : `${f.empresaId}:${f.visibilidad}`}
                onChange={(e) => {
                  const [id, vis] = e.target.value.split(':')
                  const destino = { empresaId: id ? Number(id) : null, visibilidad: (vis === 'EMPRESA' ? 'EMPRESA' : 'PUBLICA') as 'PUBLICA' | 'EMPRESA' }
                  const validas = new Set((categorias.data ?? []).filter((c) => categoriaAdmitida(c, destino)).map((c) => c.id))
                  cambiar({ ...destino, categoriaIds: f.categoriaIds.filter((x) => validas.has(x)) })
                }}
              >
                {tieneRol(usuario, 'OPOSITOR') && <option value="">{t('editor.destinoPublico')}</option>}
                {verificadas.map((e) => [
                  <option key={`${e.id}:EMPRESA`} value={`${e.id}:EMPRESA`}>
                    {t('editor.destinoEmpresa', { empresa: e.nombre })}
                  </option>,
                  <option key={`${e.id}:PUBLICA`} value={`${e.id}:PUBLICA`}>
                    {t('editor.destinoEmpresaPublica', { empresa: e.nombre })}
                  </option>,
                ])}
              </Selector>
            </Campo>
          </Tarjeta>
        )}
        {detalle?.empresaId != null && (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-marca-suave p-3 text-sm">
            <p>
              {f.visibilidad === 'EMPRESA'
                ? t('editor.deEmpresa', { empresa: nombreEmpresa ?? '' })
                : t('editor.deEmpresaPublica', { empresa: nombreEmpresa ?? '' })}
            </p>
            <Boton
              type="button"
              tamano="sm"
              variante="secundario"
              disabled={visibilidad.isPending}
              onClick={() => visibilidad.mutate(f.visibilidad === 'EMPRESA' ? 'PUBLICA' : 'EMPRESA')}
            >
              {f.visibilidad === 'EMPRESA' ? t('editor.hacerPublica') : t('editor.limitarAEmpresa')}
            </Boton>
            <ErrorOperacion error={visibilidad.error} />
          </div>
        )}

        <Tarjeta className="space-y-4">
          <h2 className="text-lg font-bold">{t('editor.clasificacion')}</h2>
          <div className="space-y-1 text-sm font-semibold">
            <span>{t('editor.temas')}</span>
            <SelectorTemas seleccionados={f.temas} cambiar={(temas) => cambiar({ temas })} />
          </div>
          <fieldset>
            <legend className="mb-2 text-sm font-semibold">{t('editor.categorias')}</legend>
            <div className="flex flex-wrap gap-2">
              {categoriasValidas.map((c) => {
                const activa = f.categoriaIds.includes(c.id!)
                return (
                  <button
                    key={c.id}
                    type="button"
                    aria-pressed={activa}
                    onClick={() =>
                      cambiar({ categoriaIds: activa ? f.categoriaIds.filter((x) => x !== c.id) : [...f.categoriaIds, c.id!] })
                    }
                    className={cn(
                      'rounded-full border px-3 py-1 text-sm',
                      activa ? 'border-marca bg-marca text-marca-contraste' : 'border-borde hover:bg-superficie-2',
                    )}
                  >
                    {c.nombre}
                  </button>
                )
              })}
            </div>
          </fieldset>
          <div className="grid gap-4 sm:grid-cols-2">
            <Campo etiqueta={t('editor.origen')}>
              <SelectorCatalogo catalogo="origen-pregunta" valor={f.origen} cambiar={(origen) => cambiar({ origen })} />
            </Campo>
            <Campo etiqueta={t('editor.detalleOrigen')} ayuda={t('editor.ayudaDetalleOrigen')}>
              <Entrada maxLength={500} value={f.detalleOrigen} onChange={(e) => cambiar({ detalleOrigen: e.target.value })} />
            </Campo>
          </div>
        </Tarjeta>

        <Tarjeta className="space-y-3">
          <h2 className="text-lg font-bold">{t('editor.fundamento')}</h2>
          <p className="text-xs text-texto-suave">{t('editor.ayudaFundamento')}</p>
          {f.fundamentos.map((x, i) => {
            const editar = (parcial: Partial<Fundamento>) =>
              cambiar({ fundamentos: f.fundamentos.map((y, j) => (j === i ? { ...y, ...parcial } : y)) })
            return (
              <div key={i} className="grid gap-2 rounded-xl border border-borde p-3 sm:grid-cols-[1fr_8rem]">
                <Campo etiqueta={t('editor.norma')}>
                  <SelectorNorma valor={x.norma} cambiar={(norma) => editar({ norma })} />
                </Campo>
                <Campo etiqueta={t('editor.articulo')}>
                  <Entrada maxLength={100} placeholder="art. 14" value={x.articulo} onChange={(e) => editar({ articulo: e.target.value })} />
                </Campo>
                <Campo etiqueta={t('editor.enlaceArticulo')} className="sm:col-span-2" ayuda={t('editor.ayudaEnlace')}>
                  <Entrada type="url" maxLength={500} placeholder="https://www.boe.es/buscar/act.php?id=…#a14" value={x.url} onChange={(e) => editar({ url: e.target.value })} />
                </Campo>
                <div className="sm:col-span-2">
                  <Boton type="button" variante="fantasma" tamano="sm" onClick={() => cambiar({ fundamentos: f.fundamentos.filter((_, j) => j !== i) })}>
                    <Trash2 /> {t('editor.quitarFundamento')}
                  </Boton>
                </div>
              </div>
            )
          })}
          {f.fundamentos.length < 10 && (
            <Boton type="button" variante="secundario" tamano="sm" onClick={() => cambiar({ fundamentos: [...f.fundamentos, { norma: null, articulo: '', url: '' }] })}>
              <Plus /> {t('editor.anadirFundamento')}
            </Boton>
          )}
        </Tarjeta>

        {intentado && errores.length > 0 && (
          <ul role="alert" className="list-disc space-y-1 rounded-xl bg-fallo-suave p-3 pl-8 text-sm text-fallo">
            {errores.map((e) => (
              <li key={e}>{e}</li>
            ))}
          </ul>
        )}
        <ErrorOperacion error={guardar.error} />
        <div className="flex flex-wrap items-center gap-3">
          {!detalle && <Casilla etiqueta={t('editor.publicarYa')} checked={f.publicar} onChange={(e) => cambiar({ publicar: e.target.checked })} />}
          <Boton type="submit" disabled={guardar.isPending}>
            <Save /> {detalle ? t('editor.guardarCambios') : t('editor.crear')}
          </Boton>
          <Guardado visible={guardado && !guardar.isPending} />
        </div>
        {detalle && <p className="text-xs text-texto-suave">{t('editor.ayudaVersiones')}</p>}
      </form>

      {detalle && <Gestion detalle={detalle} base={base} />}
    </div>
  )
}

/** Estado, versiones anteriores y reportes recibidos de una pregunta ya creada. */
function Gestion({ detalle, base }: { detalle: Detalle; base: string }) {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const [verVersiones, setVerVersiones] = useState(false)
  const id = detalle.id!
  const moderada = detalle.estado === 'EN_REVISION' || detalle.estado === 'RETIRADA'

  const actualizar = (d: Detalle) => {
    cliente.setQueryData(['pregunta', id], d)
    void cliente.invalidateQueries({ queryKey: ['mis-preguntas'] })
  }
  const publicar = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/preguntas/{id}/publicar', { params: { path: { id } } })),
    onSuccess: actualizar,
  })
  const despublicar = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/preguntas/{id}/despublicar', { params: { path: { id } } })),
    onSuccess: actualizar,
  })
  const eliminar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/preguntas/{id}', { params: { path: { id }, query: { version: detalle.version } } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['mis-preguntas'] })
      void navegar(base, { replace: true })
    },
  })
  const versiones = useQuery({
    queryKey: ['pregunta', id, 'versiones'],
    enabled: verVersiones,
    queryFn: async () => exigir(await api.GET('/api/v1/preguntas/{id}/versiones', { params: { path: { id } } })),
  })
  const reportes = useQuery({
    queryKey: ['pregunta', id, 'reportes'],
    queryFn: async () => exigir(await api.GET('/api/v1/preguntas/{id}/reportes', { params: { path: { id } } })),
  })

  return (
    <>
      <Tarjeta className="space-y-3">
        <h2 className="text-lg font-bold">{t('editor.estado')}</h2>
        <p className="text-sm text-texto-suave">{t(`editor.explicacionEstado.${detalle.estado}`, { defaultValue: '' })}</p>
        <div className="flex flex-wrap gap-2">
          {detalle.estado === 'BORRADOR' && (
            <Boton variante="secundario" tamano="sm" disabled={publicar.isPending} onClick={() => publicar.mutate()}>
              <Eye /> {t('editor.publicar')}
            </Boton>
          )}
          {detalle.estado === 'ACTIVA' && (
            <Boton variante="secundario" tamano="sm" disabled={despublicar.isPending} onClick={() => despublicar.mutate()}>
              <EyeOff /> {t('editor.despublicar')}
            </Boton>
          )}
          {!moderada && <BotonEliminar alEliminar={() => eliminar.mutate()} deshabilitado={eliminar.isPending} />}
        </div>
        <ErrorOperacion error={publicar.error ?? despublicar.error ?? eliminar.error} />
      </Tarjeta>

      {(reportes.data?.length ?? 0) > 0 && (
        <Tarjeta className="space-y-2">
          <h2 className="text-lg font-bold">{t('editor.reportes', { count: reportes.data!.length })}</h2>
          <ul className="divide-y divide-borde text-sm">
            {reportes.data!.map((r) => (
              <li key={r.id} className="space-y-0.5 py-2">
                <p>
                  <strong>{t(`reporte.motivos.${r.motivo}`, { defaultValue: r.motivo })}</strong>{' '}
                  <span className="text-texto-suave">
                    · v{r.numeroVersion} · {t(`editor.estadosReporte.${r.estado}`, { defaultValue: r.estado })}
                  </span>
                </p>
                {r.comentario && <p className="whitespace-pre-line">{r.comentario}</p>}
                {r.notaResolucion && <p className="text-texto-suave">{t('editor.notaAdmin')}: {r.notaResolucion}</p>}
              </li>
            ))}
          </ul>
        </Tarjeta>
      )}

      {base === '/admin/preguntas' && detalle.tipo === 'TEST' && <FichaRespuestas preguntaId={id} />}

      <Tarjeta className="space-y-2">
        <button type="button" className="flex items-center gap-2 text-lg font-bold" aria-expanded={verVersiones} onClick={() => setVerVersiones((v) => !v)}>
          <History className="size-5" /> {t('editor.historial')}
        </button>
        {verVersiones && (
          <ol className="space-y-3">
            {versiones.data?.map((v) => (
              <li key={v.numeroVersion} className="rounded-xl border border-borde p-3 text-sm">
                <p className="font-semibold">
                  {t('editor.version', { n: v.numeroVersion })}{' '}
                  <span className="font-normal text-texto-suave">· {v.fecha && new Date(v.fecha).toLocaleString('es-ES')}</span>
                </p>
                <p className="mt-1 whitespace-pre-line">{v.enunciado}</p>
                <ul className="mt-1 list-disc pl-5">
                  {v.opciones?.map((o) => (
                    <li key={o.id} className={cn(o.correcta && 'font-semibold text-acierto')}>
                      {o.texto}
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ol>
        )}
      </Tarjeta>
    </>
  )
}

/**
 * Pregunta basada en normativa no vigente: deja de salir en la práctica, el repaso y las
 * plantillas, y en su examen oficial sale con un aviso. Se puede deshacer.
 */
function EstadoObsoleta({ preguntaId, obsoleta, motivo }: { preguntaId: number; obsoleta: boolean; motivo: string | null }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [abierto, setAbierto] = useState(false)
  const [texto, setTexto] = useState('')
  const marcar = useMutation({
    mutationFn: async (valor: boolean) =>
      exigir(
        await api.POST('/api/v1/preguntas/{id}/obsoleta', {
          params: { path: { id: preguntaId } },
          body: { obsoleta: valor, motivo: valor ? texto.trim() || undefined : undefined },
        }),
      ),
    onSuccess: (d) => {
      cliente.setQueryData(['pregunta', preguntaId], d)
      setAbierto(false)
      void cliente.invalidateQueries({ queryKey: ['mis-preguntas'] })
      void cliente.invalidateQueries({ queryKey: ['admin-preguntas'] })
    },
  })
  if (obsoleta) {
    return (
      <Tarjeta role="status" className="space-y-2 border-fallo bg-fallo-suave/40 p-4 sm:p-4">
        <p className="flex gap-2 text-sm font-semibold">
          <AlertTriangle aria-hidden className="mt-0.5 size-4 shrink-0 text-fallo" /> {t('editor.obsoletaTitulo')}
        </p>
        <p className="text-sm">
          {t('editor.obsoletaTexto')}
          {motivo && <> {t('editor.motivoObsoleta', { motivo })}</>}
        </p>
        <Boton variante="secundario" tamano="sm" onClick={() => marcar.mutate(false)} disabled={marcar.isPending}>
          {t('editor.quitarObsoleta')}
        </Boton>
        <ErrorOperacion error={marcar.error} />
      </Tarjeta>
    )
  }
  if (!abierto) {
    return (
      <Boton variante="fantasma" tamano="sm" className="text-texto-suave" onClick={() => setAbierto(true)}>
        <AlertTriangle /> {t('editor.marcarObsoleta')}
      </Boton>
    )
  }
  return (
    <Tarjeta className="space-y-2 p-4 sm:p-4">
      <p className="text-sm">{t('editor.marcarObsoletaExplicacion')}</p>
      <form
        className="flex flex-wrap items-end gap-2"
        onSubmit={(ev) => {
          ev.preventDefault()
          marcar.mutate(true)
        }}
      >
        <Campo etiqueta={t('editor.motivoObsoletaCampo')} className="min-w-0 flex-1">
          <Entrada maxLength={500} value={texto} placeholder={t('editor.motivoObsoletaAyuda')} onChange={(ev) => setTexto(ev.target.value)} />
        </Campo>
        <Boton type="submit" variante="peligro" tamano="sm" className="mb-1" disabled={marcar.isPending}>
          {t('editor.confirmarObsoleta')}
        </Boton>
        <Boton type="button" variante="fantasma" tamano="sm" className="mb-1" onClick={() => setAbierto(false)}>
          {t('formulario.cancelar')}
        </Boton>
      </form>
      <ErrorOperacion error={marcar.error} />
    </Tarjeta>
  )
}

/** Una norma citada ha cambiado: hay que revisar la pregunta o confirmar que sigue vigente. */
function AvisoVigencia({ preguntaId }: { preguntaId: number }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const confirmar = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/preguntas/{id}/vigencia', { params: { path: { id: preguntaId } } })),
    onSuccess: (d) => {
      cliente.setQueryData(['pregunta', preguntaId], d)
      void cliente.invalidateQueries({ queryKey: ['mis-preguntas'] })
      void cliente.invalidateQueries({ queryKey: ['admin-preguntas'] })
    },
  })
  return (
    <Tarjeta role="alert" className="space-y-2 border-acento bg-acento/10 p-4 sm:p-4">
      <p className="flex gap-2 text-sm font-semibold">
        <AlertTriangle aria-hidden className="mt-0.5 size-4 shrink-0 text-acento" /> {t('editor.vigenciaTitulo')}
      </p>
      <p className="text-sm">{t('editor.vigenciaTexto')}</p>
      <Boton variante="secundario" tamano="sm" onClick={() => confirmar.mutate()} disabled={confirmar.isPending}>
        {t('editor.confirmarVigencia')}
      </Boton>
      <ErrorOperacion error={confirmar.error} />
    </Tarjeta>
  )
}
