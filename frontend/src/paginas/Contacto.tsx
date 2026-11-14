import { useMutation } from '@tanstack/react-query'
import { CheckCircle2, Send } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, Campo, Entrada, ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'

/** «Contacta con nosotros»: el mensaje llega a la bandeja de la administración. */
export function Contacto() {
  const { t } = useTranslation()
  const usuario = useSesion((s) => s.usuario)
  const [nombre, setNombre] = useState('')
  const [email, setEmail] = useState('')
  const [asunto, setAsunto] = useState('')
  const [mensaje, setMensaje] = useState('')
  const enviar = useMutation({
    mutationFn: async () =>
      exigir(
        await api.POST('/api/v1/contacto', {
          body: { nombre: nombre.trim() || undefined, email: email.trim() || undefined, asunto, mensaje },
        }),
      ),
  })

  if (enviar.isSuccess) {
    return (
      <Tarjeta className="mx-auto flex max-w-xl items-start gap-3">
        <CheckCircle2 aria-hidden className="size-8 shrink-0 text-acierto" />
        <div className="space-y-1">
          <h1 className="text-xl font-bold">{t('contacto.enviado')}</h1>
          <p className="text-sm">{t('contacto.enviadoTexto', { id: enviar.data.id })}</p>
        </div>
      </Tarjeta>
    )
  }

  return (
    <div className="mx-auto max-w-xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('contacto.titulo')}</h1>
      <p className="text-texto-suave">{usuario ? t('contacto.explicacionConSesion', { nick: usuario.nick }) : t('contacto.explicacion')}</p>
      <Tarjeta>
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault()
            enviar.mutate()
          }}
        >
          <div className="grid gap-4 sm:grid-cols-2">
            <Campo etiqueta={t('contacto.nombre')}>
              <Entrada maxLength={200} autoComplete="name" value={nombre} onChange={(e) => setNombre(e.target.value)} />
            </Campo>
            <Campo etiqueta={usuario ? t('contacto.emailOpcional') : t('contacto.email')}>
              <Entrada type="email" required={!usuario} maxLength={254} autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
            </Campo>
          </div>
          <Campo etiqueta={t('contacto.asunto')}>
            <Entrada required maxLength={200} value={asunto} onChange={(e) => setAsunto(e.target.value)} />
          </Campo>
          <Campo etiqueta={t('contacto.mensaje')} ayuda={t('contacto.mensajeAyuda')}>
            <AreaTexto required minLength={10} maxLength={5000} rows={6} value={mensaje} onChange={(e) => setMensaje(e.target.value)} />
          </Campo>
          <p className="text-xs text-texto-suave">{t('contacto.privacidad')}</p>
          <ErrorOperacion error={enviar.error} />
          <Boton type="submit" disabled={enviar.isPending}>
            <Send /> {t('contacto.enviar')}
          </Boton>
        </form>
      </Tarjeta>
    </div>
  )
}
