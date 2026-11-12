import { useMutation, useQuery } from '@tanstack/react-query'
import { Flag } from 'lucide-react'
import { useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, ErrorApi, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Tarjeta } from '@/componentes/ui/tarjeta'

/**
 * Reportar un problema en la pregunta mostrada (solo usuarios registrados). Se envía la
 * versión que se ve, para que el administrador sepa exactamente qué contenido se reportó.
 */
export function FormularioReporte({ preguntaId, versionId }: { preguntaId: number; versionId: number }) {
  const { t } = useTranslation()
  const id = useId()
  const [abierto, setAbierto] = useState(false)
  const [motivo, setMotivo] = useState('')
  const [comentario, setComentario] = useState('')

  const motivos = useQuery({
    queryKey: ['catalogo', 'motivo-reporte'],
    enabled: abierto,
    staleTime: Infinity,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/catalogos/{nombre}', { params: { path: { nombre: 'motivo-reporte' } } })),
  })

  const enviar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/preguntas/{id}/reportes', {
          params: { path: { id: preguntaId } },
          body: { motivo, comentario: comentario.trim() || undefined, versionId },
        }),
      ),
  })

  const codigoError = enviar.error instanceof ErrorApi ? enviar.error.problema.codigo : undefined
  const yaReportada = codigoError === 'reporte-duplicado'

  if (enviar.isSuccess || yaReportada) {
    return (
      <p role="status" className="text-sm text-texto-suave">
        {yaReportada ? t('reporte.yaReportada') : t('reporte.gracias')}
      </p>
    )
  }

  if (!abierto) {
    return (
      <Boton variante="fantasma" tamano="sm" onClick={() => setAbierto(true)} className="text-texto-suave">
        <Flag /> {t('reporte.abrir')}
      </Boton>
    )
  }

  return (
    // Sin propagar las teclas: Intro aquí no debe pasar a la siguiente pregunta
    <Tarjeta className="space-y-3" onKeyDown={(e) => e.stopPropagation()}>
      <form
        className="space-y-3"
        onSubmit={(e) => {
          e.preventDefault()
          if (motivo) enviar.mutate()
        }}
      >
        <h3 className="font-semibold">{t('reporte.titulo')}</h3>
        <label htmlFor={`${id}-motivo`} className="block text-sm font-semibold">
          {t('reporte.motivo')}
        </label>
        <select
          id={`${id}-motivo`}
          required
          value={motivo}
          onChange={(e) => setMotivo(e.target.value)}
          className="block h-11 w-full rounded-xl border border-borde bg-superficie px-3"
        >
          <option value="">{t('reporte.eligeMotivo')}</option>
          {motivos.data?.map((m) => (
            <option key={m.codigo} value={m.codigo}>
              {m.nombre}
            </option>
          ))}
        </select>
        <label htmlFor={`${id}-comentario`} className="block text-sm font-semibold">
          {motivo === 'OTRO' ? t('reporte.comentarioObligatorio') : t('reporte.comentario')}
        </label>
        <textarea
          id={`${id}-comentario`}
          value={comentario}
          maxLength={1000}
          required={motivo === 'OTRO'}
          rows={3}
          onChange={(e) => setComentario(e.target.value)}
          className="block w-full rounded-xl border border-borde bg-superficie p-3"
        />
        {enviar.isError && (
          <p role="alert" className="text-sm text-fallo">
            {enviar.error.message}
          </p>
        )}
        <div className="flex flex-wrap gap-2">
          <Boton type="submit" tamano="sm" disabled={!motivo || enviar.isPending}>
            {t('reporte.enviar')}
          </Boton>
          <Boton type="button" variante="fantasma" tamano="sm" onClick={() => setAbierto(false)}>
            {t('reporte.cancelar')}
          </Boton>
        </div>
      </form>
    </Tarjeta>
  )
}
