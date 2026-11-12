import { ArrowLeft } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'

/** Título de una pantalla de administración con enlace de vuelta y acciones a la derecha. */
export function CabeceraAdmin({ titulo, volver = '/admin', children }: { titulo: string; volver?: string; children?: ReactNode }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-2">
      <Link to={volver} className="inline-flex items-center gap-1 text-sm font-semibold text-marca">
        <ArrowLeft className="size-4" /> {volver === '/admin' ? t('admin.volverPanel') : t('admin.volver')}
      </Link>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-extrabold">{titulo}</h1>
        {children && <div className="flex flex-wrap gap-2">{children}</div>}
      </div>
    </div>
  )
}
