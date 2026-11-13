import { useQuery } from '@tanstack/react-query'
import { BookMarked, Building2, FileUp, Users } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'

/** Datos de la cuenta (endpoint protegido). Exportar y borrar datos llegan en la fase 5. */
export function Cuenta() {
  const { t } = useTranslation()
  const cuenta = useQuery({
    queryKey: ['cuenta'],
    queryFn: async () => exigir(await api.GET('/api/v1/cuenta')),
  })

  return (
    <div className="mx-auto max-w-xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('nav.cuenta')}</h1>
      <Tarjeta>
        {cuenta.isPending ? (
          <p>{t('comun.cargando')}</p>
        ) : cuenta.isError ? (
          <p className="text-fallo">{cuenta.error.message}</p>
        ) : (
          <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-3">
            <dt className="text-texto-suave">Nick</dt>
            <dd className="font-semibold">{cuenta.data.nick}</dd>
            <dt className="text-texto-suave">Roles</dt>
            <dd className="flex flex-wrap gap-2">
              {cuenta.data.roles?.map((r) => (
                <Etiqueta key={r}>{r}</Etiqueta>
              ))}
            </dd>
            <dt className="text-texto-suave">Telegram</dt>
            <dd>{cuenta.data.telegram ? 'Vinculado' : 'Sin vincular'}</dd>
          </dl>
        )}
      </Tarjeta>
      <Link
        to="/mis-preguntas"
        className="flex items-center gap-3 rounded-tarjeta border border-borde bg-superficie p-4 font-semibold shadow-tarjeta hover:border-marca/50"
      >
        <BookMarked aria-hidden className="size-5 text-marca" /> {t('nav.misPreguntas')}
      </Link>
      <Link
        to="/importar"
        className="flex items-center gap-3 rounded-tarjeta border border-borde bg-superficie p-4 font-semibold shadow-tarjeta hover:border-marca/50"
      >
        <FileUp aria-hidden className="size-5 text-marca" /> {t('nav.importar')}
      </Link>
      <Link
        to="/mis-grupos"
        className="flex items-center gap-3 rounded-tarjeta border border-borde bg-superficie p-4 font-semibold shadow-tarjeta hover:border-marca/50"
      >
        <Users aria-hidden className="size-5 text-marca" /> {t('misGrupos.titulo')}
      </Link>
      <Link
        to="/empresa"
        className="flex items-center gap-3 rounded-tarjeta border border-borde bg-superficie p-4 font-semibold shadow-tarjeta hover:border-marca/50"
      >
        <Building2 aria-hidden className="size-5 text-marca" /> {t('empresa.enlaceCuenta')}
      </Link>
    </div>
  )
}
