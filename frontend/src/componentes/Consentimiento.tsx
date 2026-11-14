import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Casilla, ErrorOperacion } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { CLAVE_CUENTA } from '@/lib/cuenta'

/**
 * Aceptación de la política de privacidad y los términos en el primer acceso, y de nuevo cada
 * vez que cambia su versión (plan §6). Sustituye al contenido hasta que se acepta.
 */
export function Consentimiento({ version }: { version: string }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [leido, setLeido] = useState(false)
  const aceptar = useMutation({
    mutationFn: async () => {
      const r = await api.POST('/api/v1/cuenta/consentimiento', { body: { version } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => void cliente.invalidateQueries({ queryKey: CLAVE_CUENTA }),
  })
  return (
    <Tarjeta className="mx-auto max-w-xl space-y-4">
      <div className="flex items-center gap-3">
        <ShieldCheck aria-hidden className="size-8 shrink-0 text-marca" />
        <h1 className="text-2xl font-extrabold">{t('privacidad.tituloConsentimiento')}</h1>
      </div>
      <p>{t('privacidad.explicacionConsentimiento')}</p>
      <ul className="list-disc space-y-1 pl-6 text-sm">
        <li>{t('privacidad.resumen1')}</li>
        <li>{t('privacidad.resumen2')}</li>
        <li>{t('privacidad.resumen3')}</li>
      </ul>
      <p className="text-sm">
        <Link to="/privacidad" className="font-semibold text-marca underline">
          {t('privacidad.politica')}
        </Link>{' '}
        ·{' '}
        <Link to="/terminos" className="font-semibold text-marca underline">
          {t('privacidad.terminos')}
        </Link>{' '}
        <span className="text-texto-suave">({t('privacidad.version', { version })})</span>
      </p>
      <Casilla etiqueta={t('privacidad.heLeido')} checked={leido} onChange={(e) => setLeido(e.target.checked)} />
      <Boton disabled={!leido || aceptar.isPending} onClick={() => aceptar.mutate()}>
        {t('privacidad.aceptar')}
      </Boton>
      <ErrorOperacion error={aceptar.error} />
    </Tarjeta>
  )
}
