import { useQuery } from '@tanstack/react-query'
import { Plus, Trash2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Entrada, Selector } from '@/componentes/ui/formulario'
import { MAXIMO_REGLAS, reglaVacia, type Ambito, type ReglaEditable } from '@/lib/reglas'

/** «N preguntas de esta oposición, tema o categoría», tantas filas como se quiera. */
export function EditorReglas({ reglas, cambiar }: { reglas: ReglaEditable[]; cambiar: (r: ReglaEditable[]) => void }) {
  const { t } = useTranslation()
  const oposiciones = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const categorias = useQuery({ queryKey: ['categorias'], queryFn: async () => exigir(await api.GET('/api/v1/categorias')) })
  const total = reglas.reduce((s, r) => s + (Number.isFinite(r.numPreguntas) ? r.numPreguntas : 0), 0)
  const fijar = (i: number, cambio: Partial<ReglaEditable>) => cambiar(reglas.map((r, k) => (k === i ? { ...r, ...cambio } : r)))

  return (
    <fieldset className="space-y-3">
      <legend className="font-bold">{t('examenes.reglas')}</legend>
      <ol className="space-y-3">
        {reglas.map((r, i) => (
          <li key={i} className="grid gap-2 rounded-2xl border border-borde p-3 sm:grid-cols-[9rem_1fr_6rem_auto] sm:items-end">
            <label className="text-sm font-semibold">
              {t('examenes.ambito')}
              <Selector className="mt-1" value={r.ambito} onChange={(e) => fijar(i, { ambito: e.target.value as Ambito, temaId: null, categoriaId: null })}>
                <option value="oposicion">{t('examenes.ambito_oposicion')}</option>
                <option value="tema">{t('examenes.ambito_tema')}</option>
                <option value="categoria">{t('examenes.ambito_categoria')}</option>
              </Selector>
            </label>
            <div className="grid gap-2 sm:grid-cols-2">
              {r.ambito !== 'categoria' && (
                <label className={r.ambito === 'oposicion' ? 'text-sm font-semibold sm:col-span-2' : 'text-sm font-semibold'}>
                  {t('examenes.ambito_oposicion')}
                  <Selector className="mt-1" value={r.oposicionId ?? ''} onChange={(e) => fijar(i, { oposicionId: e.target.value ? Number(e.target.value) : null, temaId: null })}>
                    <option value="">—</option>
                    {oposiciones.data?.contenido?.map((o) => (
                      <option key={o.id} value={o.id}>
                        {o.titulo}
                      </option>
                    ))}
                  </Selector>
                </label>
              )}
              {r.ambito === 'tema' && <SelectorTema oposicionId={r.oposicionId} temaId={r.temaId} cambiar={(temaId) => fijar(i, { temaId })} />}
              {r.ambito === 'categoria' && (
                <label className="text-sm font-semibold sm:col-span-2">
                  {t('examenes.ambito_categoria')}
                  <Selector className="mt-1" value={r.categoriaId ?? ''} onChange={(e) => fijar(i, { categoriaId: e.target.value ? Number(e.target.value) : null })}>
                    <option value="">—</option>
                    {categorias.data?.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.nombre}
                      </option>
                    ))}
                  </Selector>
                </label>
              )}
            </div>
            <label className="text-sm font-semibold">
              {t('examenes.preguntas')}
              <Entrada type="number" min={1} max={200} className="mt-1" value={r.numPreguntas} onChange={(e) => fijar(i, { numPreguntas: e.target.valueAsNumber })} />
            </label>
            <Boton variante="fantasma" tamano="icono" type="button" aria-label={t('examenes.quitarRegla', { n: i + 1 })} onClick={() => cambiar(reglas.filter((_, k) => k !== i))} disabled={reglas.length === 1}>
              <Trash2 />
            </Boton>
          </li>
        ))}
      </ol>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Boton variante="secundario" tamano="sm" type="button" onClick={() => cambiar([...reglas, reglaVacia()])} disabled={reglas.length >= MAXIMO_REGLAS}>
          <Plus /> {t('examenes.anadirRegla')}
        </Boton>
        <p className="text-sm font-semibold">{t('examenes.totalPreguntas', { count: total })}</p>
      </div>
    </fieldset>
  )
}

function SelectorTema({ oposicionId, temaId, cambiar }: { oposicionId: number | null; temaId: number | null; cambiar: (id: number | null) => void }) {
  const { t } = useTranslation()
  const temas = useQuery({
    queryKey: ['temas', oposicionId],
    enabled: oposicionId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones/{id}/temas', { params: { path: { id: oposicionId! } } })),
  })
  return (
    <label className="text-sm font-semibold">
      {t('examenes.ambito_tema')}
      <Selector className="mt-1" value={temaId ?? ''} disabled={oposicionId === null} onChange={(e) => cambiar(e.target.value ? Number(e.target.value) : null)}>
        <option value="">—</option>
        {temas.data?.map((tema) => (
          <option key={tema.id} value={tema.id}>
            {tema.titulo}
          </option>
        ))}
      </Selector>
    </label>
  )
}
