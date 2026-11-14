import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2, Shuffle } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, Campo, Casilla, Entrada, ErrorOperacion, Selector } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'

/**
 * Formulario público de solicitud de retirada por derechos de autor (plan §6): no hace falta
 * cuenta. Lo revisa un administrador.
 */
export function SolicitudRetirada() {
  const { t } = useTranslation()
  const [parametros] = useSearchParams()
  // Se llega desde el enlace bajo una pregunta: se muestra su enunciado, no su número
  const preguntaId = Number(parametros.get('pregunta')) || null
  const pregunta = useQuery({
    queryKey: ['retirada', 'pregunta', preguntaId],
    enabled: preguntaId !== null,
    queryFn: async () =>
      exigir(await api.GET('/api/v1/solicitudes-retirada/pregunta/{id}', { params: { path: { id: preguntaId! } } })),
  })
  const [nombre, setNombre] = useState('')
  const [email, setEmail] = useState('')
  const [relacion, setRelacion] = useState<'TITULAR' | 'REPRESENTANTE'>('TITULAR')
  const [obra, setObra] = useState('')
  const [descripcion, setDescripcion] = useState('')
  const [declaracion, setDeclaracion] = useState(false)
  const enviar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/solicitudes-retirada', {
          body: { preguntaId: preguntaId!, nombre, email, relacion, obra, descripcion, declaracion },
        }),
      ),
  })

  if (enviar.isSuccess) {
    return (
      <Tarjeta className="mx-auto flex max-w-xl items-start gap-3">
        <CheckCircle2 aria-hidden className="size-8 shrink-0 text-acierto" />
        <div className="space-y-1">
          <h1 className="text-xl font-bold">{t('retirada.enviada')}</h1>
          <p className="text-sm">{t('retirada.enviadaTexto', { id: enviar.data.id })}</p>
        </div>
      </Tarjeta>
    )
  }

  if (preguntaId === null || pregunta.isError) {
    return (
      <div className="mx-auto max-w-xl space-y-4">
        <h1 className="text-3xl font-extrabold">{t('retirada.titulo')}</h1>
        <Tarjeta className="space-y-3">
          <p>{preguntaId === null ? t('retirada.comoLlegar') : t('retirada.noDisponible')}</p>
          <Boton variante="secundario" comoHijo>
            <Link to="/practicar">
              <Shuffle /> {t('retirada.irPracticar')}
            </Link>
          </Boton>
        </Tarjeta>
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('retirada.titulo')}</h1>
      <p className="text-texto-suave">{t('retirada.explicacion')}</p>
      <Tarjeta>
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault()
            enviar.mutate()
          }}
        >
          <div className="space-y-1 text-sm">
            <p className="font-semibold">{t('retirada.pregunta')}</p>
            <blockquote aria-busy={pregunta.isPending} className="rounded-xl border-l-4 border-marca bg-superficie-2 p-3 font-normal">
              {pregunta.data?.enunciado ?? t('comun.cargando')}
            </blockquote>
          </div>
          <Campo etiqueta={t('retirada.nombre')}>
            <Entrada required maxLength={200} autoComplete="name" value={nombre} onChange={(e) => setNombre(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('retirada.email')} ayuda={t('retirada.ayudaEmail')}>
            <Entrada required type="email" maxLength={254} autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('retirada.relacion')}>
            <Selector value={relacion} onChange={(e) => setRelacion(e.target.value as 'TITULAR' | 'REPRESENTANTE')}>
              <option value="TITULAR">{t('retirada.titular')}</option>
              <option value="REPRESENTANTE">{t('retirada.representante')}</option>
            </Selector>
          </Campo>
          <Campo etiqueta={t('retirada.obra')} ayuda={t('retirada.ayudaObra')}>
            <Entrada required maxLength={500} value={obra} onChange={(e) => setObra(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('retirada.descripcion')} ayuda={t('retirada.ayudaDescripcion')}>
            <AreaTexto required minLength={20} maxLength={5000} rows={5} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} />
          </Campo>
          <Casilla etiqueta={t('retirada.declaracion')} checked={declaracion} onChange={(e) => setDeclaracion(e.target.checked)} />
          <p className="text-xs text-texto-suave">{t('retirada.privacidad')}</p>
          <Boton type="submit" disabled={!declaracion || !pregunta.data || enviar.isPending}>
            {t('retirada.enviar')}
          </Boton>
          <ErrorOperacion error={enviar.error} />
        </form>
      </Tarjeta>
    </div>
  )
}
