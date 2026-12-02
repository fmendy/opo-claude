import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarCheck } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { useMisOposiciones } from '@/lib/misOposiciones'
import { zonaUsuario } from '@/lib/repaso'

/** Alta de un plan: oposición (las del usuario primero), convocatoria, fecha del examen y semanas de repaso. */
export function NuevoPlan({ cancelar, alCrear }: { cancelar?: () => void; alCrear?: (id: number) => void }) {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const cliente = useQueryClient()
  const mias = useMisOposiciones()
  const todas = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const idsMias = (mias.data ?? []).map((o) => o.id!)
  const opciones = [...(todas.data?.contenido ?? [])].sort((a, b) => Number(idsMias.includes(b.id!)) - Number(idsMias.includes(a.id!)))
  const [elegida, setElegida] = useState<number | null>(null)
  const oposicionId = elegida ?? idsMias[0] ?? null
  const convocatorias = useQuery({
    queryKey: ['convocatorias', oposicionId],
    enabled: oposicionId !== null,
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones/{id}/convocatorias', { params: { path: { id: oposicionId! } } })),
  })
  // La más reciente primero y, a igual fecha, la de ingreso libre antes que la de promoción interna
  const ordenadas = [...(convocatorias.data ?? [])].sort(
    (a, b) => (b.fechaConvocatoria ?? '').localeCompare(a.fechaConvocatoria ?? '') || Number(a.promocionInterna ?? false) - Number(b.promocionInterna ?? false),
  )
  const [convocatoria, setConvocatoria] = useState<number | null>(null)
  const convocatoriaId = convocatoria ?? ordenadas[0]?.id ?? null
  const [fecha, setFecha] = useState('')
  const [repaso, setRepaso] = useState('2')
  const crear = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/planes-estudio', {
          params: { query: { zona: zonaUsuario() } },
          body: { convocatoriaId: convocatoriaId!, fechaExamen: fecha, semanasRepaso: Number(repaso) },
        }),
      ),
    onSuccess: (p) => {
      void cliente.invalidateQueries({ queryKey: ['planes-estudio'] })
      if (alCrear) alCrear(p.resumen!.id!)
      else navegar(`/plan/${p.resumen?.id}`)
    },
  })
  return (
    <Tarjeta>
      <form
        className="space-y-3"
        onSubmit={(e) => {
          e.preventDefault()
          crear.mutate()
        }}
      >
        <h2 className="font-bold">{t('plan.nuevo')}</h2>
        <div className="grid gap-3 sm:grid-cols-2">
          <Campo etiqueta={t('practicar.oposicion')}>
            <Selector required value={oposicionId ?? ''} onChange={(e) => { setElegida(e.target.value ? Number(e.target.value) : null); setConvocatoria(null) }}>
              <option value="">—</option>
              {opciones.map((o) => (
                <option key={o.id} value={o.id}>
                  {o.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
          <Campo etiqueta={t('plan.convocatoria')} ayuda={t('plan.convocatoriaAyuda')}>
            <Selector required value={convocatoriaId ?? ''} disabled={oposicionId === null} onChange={(e) => setConvocatoria(e.target.value ? Number(e.target.value) : null)}>
              {ordenadas.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.titulo}
                </option>
              ))}
            </Selector>
          </Campo>
          <Campo etiqueta={t('plan.fechaExamen')} ayuda={t('plan.fechaExamenAyuda')}>
            <Entrada type="date" required value={fecha} onChange={(e) => setFecha(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('plan.semanasRepaso')} ayuda={t('plan.semanasRepasoAyuda')}>
            <Entrada type="number" min={0} max={26} required value={repaso} onChange={(e) => setRepaso(e.target.value)} />
          </Campo>
        </div>
        <ErrorOperacion error={crear.error} />
        <div className="flex flex-wrap gap-2">
          <Boton type="submit" disabled={crear.isPending || convocatoriaId === null}>
            <CalendarCheck /> {t('plan.crear')}
          </Boton>
          {cancelar && (
            <Boton type="button" variante="secundario" onClick={cancelar}>
              {t('formulario.cancelar')}
            </Boton>
          )}
        </div>
      </form>
    </Tarjeta>
  )
}
