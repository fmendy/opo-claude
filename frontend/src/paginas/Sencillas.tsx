import { Construction } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Tarjeta } from '@/componentes/ui/tarjeta'

/** Marcador de una sección que llega en una fase posterior. */
export function Proximamente({ titulo, fase }: { titulo: string; fase: number }) {
  const { t } = useTranslation()
  return (
    <div className="mx-auto max-w-xl space-y-4">
      <h1 className="text-3xl font-extrabold">{titulo}</h1>
      <Tarjeta className="flex items-center gap-4 text-texto-suave">
        <Construction aria-hidden className="size-8 shrink-0 text-acento" />
        <p>
          {t('comun.proximamente')} (fase {fase}).
        </p>
      </Tarjeta>
    </div>
  )
}

/** Página 404. */
export function NoEncontrada() {
  const { t } = useTranslation()
  return (
    <Tarjeta className="mx-auto max-w-md text-center">
      <p className="font-titulo text-5xl font-extrabold text-marca">404</p>
      <p className="mt-2">{t('comun.noEncontrada')}</p>
      <Link to="/" className="mt-4 inline-block font-semibold text-marca underline">
        {t('comun.volverInicio')}
      </Link>
    </Tarjeta>
  )
}
