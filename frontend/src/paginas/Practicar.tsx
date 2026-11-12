import { useMutation, useQuery } from '@tanstack/react-query'
import { Shuffle, SlidersHorizontal } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { api, exigir, ErrorApi } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { useSesion } from '@/auth/sesion'
import { FormularioReporte } from '@/componentes/FormularioReporte'
import { TarjetaPregunta, type Correccion } from '@/componentes/TarjetaPregunta'
import { Boton } from '@/componentes/ui/boton'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { cn } from '@/lib/utils'

type PreguntaPractica = components['schemas']['PreguntaPractica']

interface Filtros {
  oposicionId: number | null
  temaIds: number[]
  categoriaIds: number[]
  incluirDesarrollo: boolean
}

/** Cuántas preguntas recientes se evitan al pedir la siguiente (los anónimos no guardan nada en el servidor). */
const RECIENTES = 30

function filtrosDeUrl(p: URLSearchParams): Filtros {
  const id = (nombre: string) => {
    const n = Number(p.get(nombre))
    return Number.isInteger(n) && n > 0 ? n : null
  }
  const tema = id('temaId')
  const categoria = id('categoriaId')
  return {
    oposicionId: id('oposicionId'),
    temaIds: tema ? [tema] : [],
    categoriaIds: categoria ? [categoria] : [],
    incluirDesarrollo: false,
  }
}

/** Práctica con preguntas aleatorias (plan §7.1). */
export function Practicar() {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const [parametros] = useSearchParams()
  // Los enlaces de las estadísticas abren la práctica ya filtrada (?oposicionId=&temaId=&categoriaId=)
  const [filtros, setFiltros] = useState<Filtros>(() => filtrosDeUrl(parametros))
  const [verFiltros, setVerFiltros] = useState(false)
  const [pregunta, setPregunta] = useState<PreguntaPractica | null>(null)
  // Cambia en cada pregunta servida: la tarjeta se reinicia aunque se repita la misma pregunta.
  const [ronda, setRonda] = useState(0)
  const recientes = useRef<number[]>([])
  const mostradaEn = useRef(0)

  const pedir = useMutation({
    mutationFn: async (f: Filtros) =>
      exigir(
        await api.POST('/api/v1/preguntas/aleatoria', {
          body: {
            oposicionId: f.oposicionId ?? undefined,
            temaIds: f.temaIds,
            categoriaIds: f.categoriaIds,
            incluirDesarrollo: f.incluirDesarrollo,
            excluirIds: recientes.current,
          },
        }),
      ),
    onSuccess: (p) => {
      recientes.current = [p.id!, ...recientes.current.filter((x) => x !== p.id)].slice(0, RECIENTES)
      mostradaEn.current = performance.now()
      setPregunta(p)
      setRonda((r) => r + 1)
    },
  })
  const { mutate } = pedir

  const siguiente = useCallback(() => mutate(filtros), [mutate, filtros])

  // Primera pregunta al entrar y cada vez que cambian los filtros.
  useEffect(() => {
    mutate(filtros)
  }, [mutate, filtros])

  async function corregir(opcionId: number | null): Promise<Correccion> {
    const tiempoMs = Math.round(performance.now() - mostradaEn.current)
    const c = exigir(
      await api.POST('/api/v1/preguntas/{id}/corregir', {
        params: { path: { id: pregunta!.id! } },
        body: { versionId: pregunta!.versionId!, opcionId: opcionId ?? undefined, tiempoMs },
      }),
    )
    const fundamento = (c.fundamentos ?? [])
      .map((f) => [f.normaTitulo, f.articulo].filter(Boolean).join(', '))
      .join(' · ')
    return {
      opcionCorrectaId: c.opcionCorrectaId ?? null,
      explicacion: c.explicacion,
      fundamento: fundamento || null,
      nota: c.guardada ? null : t('practicar.sinGuardar'),
    }
  }

  const sinPreguntas = pedir.error instanceof ErrorApi && pedir.error.problema.codigo === 'sin-preguntas'
  const metadatos = pregunta
    ? [
        ...(pregunta.oposiciones ?? []).map((o) => o.nombre!),
        ...(pregunta.temas ?? []).map((tm) => tm.titulo!),
        ...(pregunta.categorias ?? []).map((c) => c.nombre!),
      ]
    : []

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      <div className="flex items-center justify-between gap-3">
        <h1 className="text-3xl font-extrabold">{t('nav.practicar')}</h1>
        <Boton variante="secundario" tamano="sm" onClick={() => setVerFiltros((v) => !v)} aria-expanded={verFiltros}>
          <SlidersHorizontal /> {t('practicar.filtros')}
        </Boton>
      </div>

      {verFiltros && <PanelFiltros filtros={filtros} cambiar={setFiltros} />}

      {!usuario && (
        <p className="text-sm text-texto-suave">
          {t('practicar.anonimo')}{' '}
          <Link to="/entrar" className="font-semibold text-marca underline">
            {t('nav.entrar')}
          </Link>
        </p>
      )}

      {sinPreguntas ? (
        <Tarjeta className="space-y-3 text-center">
          <p className="font-semibold">{t('practicar.sinPreguntas')}</p>
          <Boton variante="secundario" onClick={() => setVerFiltros(true)}>
            {t('practicar.cambiarFiltros')}
          </Boton>
        </Tarjeta>
      ) : pedir.isError ? (
        <Tarjeta className="space-y-3 text-center">
          <p className="text-fallo">{pedir.error.message}</p>
          <Boton onClick={siguiente}>
            <Shuffle /> {t('practicar.reintentar')}
          </Boton>
        </Tarjeta>
      ) : pregunta ? (
        <>
          <TarjetaPregunta
            key={ronda}
            enunciado={pregunta.enunciado!}
            opciones={(pregunta.opciones ?? []).map((o) => ({ id: o.id!, texto: o.texto! }))}
            tipo={pregunta.tipo === 'DESARROLLO' ? 'DESARROLLO' : 'TEST'}
            metadatos={metadatos}
            corregir={corregir}
            alSiguiente={siguiente}
          />
          {usuario && <FormularioReporte key={`reporte-${ronda}`} preguntaId={pregunta.id!} versionId={pregunta.versionId!} />}
        </>
      ) : (
        <div aria-busy="true" aria-label={t('comun.cargando')} className="h-80 animate-pulse rounded-tarjeta bg-superficie-2" />
      )}
    </div>
  )
}

function PanelFiltros({ filtros, cambiar }: { filtros: Filtros; cambiar: (f: Filtros) => void }) {
  const { t } = useTranslation()
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const temas = useQuery({
    queryKey: ['temas', filtros.oposicionId],
    enabled: filtros.oposicionId !== null,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/oposiciones/{id}/temas', { params: { path: { id: filtros.oposicionId! } } })),
  })
  const categorias = useQuery({
    queryKey: ['categorias'],
    queryFn: async () => exigir(await api.GET('/api/v1/categorias')),
  })

  const alternar = (lista: number[], id: number) => (lista.includes(id) ? lista.filter((x) => x !== id) : [...lista, id])

  return (
    <Tarjeta className="space-y-5">
      <label className="block text-sm font-semibold">
        {t('practicar.oposicion')}
        <select
          value={filtros.oposicionId ?? ''}
          onChange={(e) => cambiar({ ...filtros, oposicionId: e.target.value ? Number(e.target.value) : null, temaIds: [] })}
          className="mt-1 block h-11 w-full rounded-xl border border-borde bg-superficie px-3 font-normal"
        >
          <option value="">{t('practicar.todas')}</option>
          {oposiciones.data?.contenido?.map((o) => (
            <option key={o.id} value={o.id}>
              {o.titulo}
            </option>
          ))}
        </select>
      </label>

      {filtros.oposicionId !== null && (temas.data?.length ?? 0) > 0 && (
        <GrupoChips
          titulo={t('practicar.temas')}
          elementos={(temas.data ?? []).map((tm) => ({ id: tm.id!, nombre: tm.titulo! }))}
          elegidos={filtros.temaIds}
          alternar={(id) => cambiar({ ...filtros, temaIds: alternar(filtros.temaIds, id) })}
        />
      )}

      {(categorias.data?.length ?? 0) > 0 && (
        <GrupoChips
          titulo={t('practicar.categorias')}
          elementos={(categorias.data ?? []).map((c) => ({ id: c.id!, nombre: c.nombre! }))}
          elegidos={filtros.categoriaIds}
          alternar={(id) => cambiar({ ...filtros, categoriaIds: alternar(filtros.categoriaIds, id) })}
        />
      )}

      <label className="flex items-center gap-3 text-sm font-semibold">
        <input
          type="checkbox"
          checked={filtros.incluirDesarrollo}
          onChange={(e) => cambiar({ ...filtros, incluirDesarrollo: e.target.checked })}
          className="size-5 accent-[var(--marca)]"
        />
        {t('practicar.incluirDesarrollo')}
      </label>
    </Tarjeta>
  )
}

function GrupoChips({
  titulo,
  elementos,
  elegidos,
  alternar,
}: {
  titulo: string
  elementos: { id: number; nombre: string }[]
  elegidos: number[]
  alternar: (id: number) => void
}) {
  return (
    <fieldset>
      <legend className="mb-2 text-sm font-semibold">{titulo}</legend>
      <div className="flex flex-wrap gap-2">
        {elementos.map((e) => {
          const activo = elegidos.includes(e.id)
          return (
            <button
              key={e.id}
              type="button"
              aria-pressed={activo}
              onClick={() => alternar(e.id)}
              className={cn(
                'rounded-full border px-3 py-1.5 text-sm transition-colors',
                activo ? 'border-marca bg-marca text-marca-contraste' : 'border-borde bg-superficie hover:bg-superficie-2',
              )}
            >
              {e.nombre}
            </button>
          )
        })}
      </div>
    </fieldset>
  )
}
