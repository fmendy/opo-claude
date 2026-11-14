import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'

/** Pie: enlaces de interés por categoría (los mantiene la administración), páginas legales, contacto y versión. */
export function PiePagina() {
  const { t } = useTranslation()
  const enlaces = useQuery({
    queryKey: ['enlaces-interes'],
    staleTime: 10 * 60_000,
    queryFn: async () => exigir(await api.GET('/api/v1/enlaces')),
  })
  return (
    <footer className="mx-auto w-full max-w-5xl space-y-5 border-t border-borde/70 px-4 pb-28 pt-6 text-xs text-texto-suave md:pb-6">
      {(enlaces.data?.length ?? 0) > 0 && (
        <nav aria-label={t('pie.enlacesInteres')} className="space-y-3">
          <h2 className="text-sm font-bold text-texto">{t('pie.enlacesInteres')}</h2>
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {enlaces.data!.map((g) => (
              <section key={g.id} aria-label={g.nombre} className="space-y-1.5">
                <h3 className="font-semibold uppercase tracking-wide">{g.nombre}</h3>
                <ul className="space-y-1">
                  {(g.enlaces ?? []).map((e) => (
                    <li key={e.id}>
                      <a href={e.url} target="_blank" rel="noopener noreferrer" title={e.descripcion ?? undefined} className="hover:text-texto hover:underline">
                        {e.titulo}
                      </a>
                    </li>
                  ))}
                </ul>
              </section>
            ))}
          </div>
        </nav>
      )}
      <div className="flex flex-wrap items-center gap-x-4 gap-y-1">
        <Link to="/oposiciones" className="hover:text-texto">
          {t('nav.oposiciones')}
        </Link>
        <a href="/guia-usuario.pdf" download="guia-usuario.pdf" className="hover:text-texto">
          {t('pie.guia')}
        </a>
        <Link to="/contacto" className="hover:text-texto">
          {t('pie.contacto')}
        </Link>
        <Link to="/privacidad" className="hover:text-texto">
          {t('privacidad.politica')}
        </Link>
        <Link to="/terminos" className="hover:text-texto">
          {t('privacidad.terminos')}
        </Link>
        <Link to="/retirada" className="hover:text-texto">
          {t('retirada.enlace')}
        </Link>
        <span className="ml-auto" title={t('pie.version')}>
          {t('pie.versionN', { version: __VERSION_APP__ })}
        </span>
      </div>
    </footer>
  )
}
