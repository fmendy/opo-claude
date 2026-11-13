import { zodResolver } from '@hookform/resolvers/zod'
import { useCallback, useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useLocation, useNavigate } from 'react-router'
import { z } from 'zod'
import { api, exigir, ErrorApi } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { EntrarConTelegram } from '@/componentes/EntrarConTelegram'
import { Building2, ShieldCheck, UserRound } from 'lucide-react'
import { Boton } from '@/componentes/ui/boton'
import { Tarjeta } from '@/componentes/ui/tarjeta'

const esquemaDesarrollo = z.object({
  nick: z.string().regex(/^[a-z0-9_-]{3,40}$/, '3 a 40 caracteres: minúsculas, números, - o _'),
  rol: z.enum(['OPOSITOR', 'EMPRESA', 'ADMINISTRADOR']),
})
type DatosDesarrollo = z.infer<typeof esquemaDesarrollo>

/** Usuarios de prueba que crea el backend en el perfil dev (UsuariosDemostracion). */
const USUARIOS_PRUEBA = [
  { nick: 'demo-admin', rol: 'ADMINISTRADOR', icono: ShieldCheck, clave: 'entrarAdmin' },
  { nick: 'demo-empresa', rol: 'OPOSITOR', icono: Building2, clave: 'entrarEmpresa' },
  { nick: 'demo-opositor', rol: 'OPOSITOR', icono: UserRound, clave: 'entrarOpositor' },
] as const

/** Pantalla de acceso: con Telegram y, solo en local, un acceso de desarrollo. */
export function Entrar() {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const ubicacion = useLocation()
  const iniciar = useSesion((s) => s.iniciar)
  const desde = (ubicacion.state as { desde?: string } | null)?.desde ?? '/'
  const alEntrar = useCallback(
    (acceso: string, refresco: string) => {
      iniciar(acceso, refresco)
      void navegar(desde, { replace: true })
    },
    [iniciar, navegar, desde],
  )
  return (
    <div className="mx-auto max-w-md space-y-6">
      <h1 className="text-3xl font-extrabold">{t('acceso.titulo')}</h1>
      <Tarjeta>
        <EntrarConTelegram alEntrar={alEntrar} />
      </Tarjeta>
      {import.meta.env.DEV && <AccesoDesarrollo />}
    </div>
  )
}

function AccesoDesarrollo() {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const iniciar = useSesion((s) => s.iniciar)
  const [error, setError] = useState<string | null>(null)
  const [entrando, setEntrando] = useState(false)
  const { register, handleSubmit, formState } = useForm<DatosDesarrollo>({
    resolver: zodResolver(esquemaDesarrollo),
    defaultValues: { nick: 'opositor-demo', rol: 'OPOSITOR' },
  })

  async function entrar(datos: DatosDesarrollo) {
    setError(null)
    try {
      // Endpoint solo de desarrollo: no forma parte del contrato OpenAPI de producción.
      const respuesta = await fetch('/api/v1/auth/desarrollo/enlace', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ nick: datos.nick, roles: [datos.rol] }),
      })
      if (!respuesta.ok) throw new ErrorApi(respuesta.status, await respuesta.json().catch(() => ({})))
      const enlace = (await respuesta.json()) as { token: string }
      const par = exigir(await api.POST('/api/v1/auth/enlace/canjear', { body: { token: enlace.token } }))
      iniciar(par.tokenAcceso!, par.tokenRefresco!)
      void navegar('/')
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : String(e))
    }
  }

  return (
    <Tarjeta className="border-dashed">
      <h2 className="text-lg font-bold">{t('acceso.desarrollo')}</h2>
      <p className="mb-4 text-sm text-texto-suave">{t('acceso.desarrolloAyuda')}</p>
      <div role="group" aria-label={t('acceso.usuariosPrueba')} className="mb-4 grid gap-2">
        {USUARIOS_PRUEBA.map(({ nick, rol, icono: Icono, clave }) => (
          <Boton
            key={nick}
            type="button"
            variante="secundario"
            disabled={formState.isSubmitting || entrando}
            onClick={async () => {
              setEntrando(true)
              await entrar({ nick, rol })
              setEntrando(false)
            }}
            className="justify-start"
          >
            <Icono /> {t(`acceso.${clave}`)} <span className="font-mono text-xs font-normal text-texto-suave">{nick}</span>
          </Boton>
        ))}
      </div>
      <p className="mb-2 text-sm font-semibold">{t('acceso.otroUsuario')}</p>
      <form onSubmit={handleSubmit(entrar)} className="space-y-4" noValidate>
        <label className="block text-sm font-semibold">
          {t('acceso.nick')}
          <input
            {...register('nick')}
            autoComplete="username"
            aria-invalid={formState.errors.nick ? true : undefined}
            className="mt-1 block h-11 w-full rounded-xl border border-borde bg-superficie px-3 font-normal"
          />
          {formState.errors.nick && <span className="mt-1 block text-fallo">{formState.errors.nick.message}</span>}
        </label>
        <label className="block text-sm font-semibold">
          {t('acceso.rol')}
          <select {...register('rol')} className="mt-1 block h-11 w-full rounded-xl border border-borde bg-superficie px-3 font-normal">
            <option value="OPOSITOR">Opositor</option>
            <option value="EMPRESA">Empresa</option>
            <option value="ADMINISTRADOR">Administrador</option>
          </select>
        </label>
        {error && <p role="alert" className="text-sm text-fallo">{error}</p>}
        <Boton type="submit" disabled={formState.isSubmitting} className="w-full">
          {t('nav.entrar')}
        </Boton>
      </form>
    </Tarjeta>
  )
}
