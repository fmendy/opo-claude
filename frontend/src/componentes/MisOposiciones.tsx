import { useQuery } from '@tanstack/react-query'
import { Check, Star } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { ListaSeleccion } from '@/componentes/ListaSeleccion'
import { Boton } from '@/componentes/ui/boton'
import { ErrorOperacion } from '@/componentes/ui/formulario'
import { useFijarMisOposiciones, useMisOposiciones } from '@/lib/misOposiciones'

/** Elegir las oposiciones que se preparan (en la cuenta y en el inicio, si aún no hay ninguna). */
export function ElegirMisOposiciones({ alGuardar }: { alGuardar?: () => void }) {
  const { t } = useTranslation()
  const mias = useMisOposiciones()
  const todas = useQuery({
    queryKey: ['oposiciones', 'todas'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 100 } } })),
  })
  const fijar = useFijarMisOposiciones()
  const [elegidas, setElegidas] = useState<number[] | null>(null)
  const actuales = elegidas ?? (mias.data ?? []).map((o) => o.id!)
  return (
    <div className="space-y-3">
      <ListaSeleccion
        titulo={t('misOposiciones.titulo')}
        textoVacio={t('misOposiciones.ninguna')}
        elementos={(todas.data?.contenido ?? []).map((o) => ({ id: o.id!, nombre: o.titulo! }))}
        elegidos={actuales}
        cambiar={setElegidas}
      />
      <div className="flex flex-wrap items-center gap-3">
        <Boton
          tamano="sm"
          disabled={fijar.isPending || elegidas === null}
          onClick={() =>
            fijar.mutate(actuales, {
              onSuccess: () => {
                setElegidas(null)
                alGuardar?.()
              },
            })
          }
        >
          <Check /> {t('misOposiciones.guardar')}
        </Boton>
        {fijar.isSuccess && elegidas === null && <span role="status" className="text-sm text-acierto">{t('misOposiciones.guardadas')}</span>}
      </div>
      <ErrorOperacion error={fijar.error} />
    </div>
  )
}

/** Botón de la ficha de una oposición para añadirla a «mis oposiciones» o quitarla. */
export function BotonMiOposicion({ oposicionId }: { oposicionId: number }) {
  const { t } = useTranslation()
  const mias = useMisOposiciones()
  const fijar = useFijarMisOposiciones()
  if (!mias.data) return null
  const ids = mias.data.map((o) => o.id!)
  const es = ids.includes(oposicionId)
  return (
    <Boton
      variante={es ? 'secundario' : 'fantasma'}
      aria-pressed={es}
      disabled={fijar.isPending}
      onClick={() => fijar.mutate(es ? ids.filter((id) => id !== oposicionId) : [...ids, oposicionId])}
    >
      <Star className={es ? 'fill-acento text-acento' : ''} /> {es ? t('misOposiciones.laPreparas') : t('misOposiciones.anadir')}
    </Boton>
  )
}
