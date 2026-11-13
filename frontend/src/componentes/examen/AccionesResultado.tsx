import { useMutation } from '@tanstack/react-query'
import { Download, RotateCcw, Save } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { api, descargarFichero, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Entrada, ErrorOperacion } from '@/componentes/ui/formulario'
import type { Intento } from '@/lib/examenes'

/** Tras corregir: repetir, descargar el PDF y guardar las preguntas como plantilla. */
export function AccionesResultado({ intento }: { intento: Intento }) {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const [titulo, setTitulo] = useState('')
  const [guardando, setGuardando] = useState(false)
  const repetir = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/intentos', {
          body: { examenOficialId: intento.examenOficialId, plantillaId: intento.plantillaId, modo: intento.modo },
        }),
      ),
    onSuccess: (nuevo) => navegar(`/examenes/intentos/${nuevo.id}`),
  })
  const guardar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/intentos/{id}/plantilla', {
          params: { path: { id: intento.id! } },
          body: { titulo: titulo.trim() },
        }),
      ),
    onSuccess: (p) => navegar(`/examenes/plantillas/${p.resumen?.id}`),
  })
  const pdf = useMutation({
    mutationFn: () =>
      intento.examenOficialId
        ? descargarFichero(`/api/v1/examenes/oficiales/${intento.examenOficialId}/pdf`, `examen-${intento.examenOficialId}.zip`)
        : descargarFichero(`/api/v1/plantillas/${intento.plantillaId}/pdf`, `plantilla-${intento.plantillaId}.zip`),
  })
  const puedeRepetir = intento.examenOficialId !== undefined || intento.plantillaId !== undefined
  const puedePdf = puedeRepetir

  return (
    <div className="space-y-3 border-t border-borde pt-4">
      <div className="flex flex-wrap gap-2">
        {puedeRepetir && (
          <Boton variante="secundario" tamano="sm" onClick={() => repetir.mutate()} disabled={repetir.isPending}>
            <RotateCcw /> {t('examenes.repetir')}
          </Boton>
        )}
        {puedePdf && (
          <Boton variante="secundario" tamano="sm" onClick={() => pdf.mutate()} disabled={pdf.isPending}>
            <Download /> {t('examenes.descargarPdf')}
          </Boton>
        )}
        {!intento.examenOficialId && !guardando && (
          <Boton variante="secundario" tamano="sm" onClick={() => setGuardando(true)}>
            <Save /> {t('examenes.guardarComoPlantilla')}
          </Boton>
        )}
        <Boton variante="fantasma" tamano="sm" comoHijo>
          <Link to="/examenes">{t('examenes.volverCatalogo')}</Link>
        </Boton>
      </div>
      {guardando && (
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            guardar.mutate()
          }}
        >
          <label className="min-w-0 flex-1 basis-60 text-sm font-semibold">
            {t('examenes.tituloPlantilla')}
            <Entrada required maxLength={300} value={titulo} onChange={(e) => setTitulo(e.target.value)} className="mt-1" />
          </label>
          <Boton type="submit" tamano="sm" disabled={guardar.isPending || !titulo.trim()}>
            {t('formulario.guardar')}
          </Boton>
        </form>
      )}
      <ErrorOperacion error={repetir.error ?? guardar.error ?? pdf.error} />
    </div>
  )
}
