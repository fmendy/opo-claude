import { useQuery } from '@tanstack/react-query'
import { BookMarked, Megaphone, Briefcase, Building2, ClipboardList, Copyright, Gauge, FileQuestion, Link2, Mail, Package, Scale, ShieldCheck, Tags, Users } from 'lucide-react'
import type { ComponentType } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'

/** Panel de administración: acceso a cada sección, con lo pendiente de revisar destacado. */
export function PanelAdmin() {
  const { t } = useTranslation()
  const cola = useQuery({
    queryKey: ['revision', 'cola'],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/revision', { params: { query: { tamano: 50 } } })),
  })
  const pendientes = cola.data?.totalElementos ?? 0
  const empresas = useQuery({
    queryKey: ['admin', 'empresas', 'PENDIENTE_VERIFICACION', 0],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/empresas', { params: { query: { estado: 'PENDIENTE_VERIFICACION', pagina: 0, tamano: 20 } } })),
  })
  const pendientesEmpresas = empresas.data?.totalElementos ?? 0
  const retiradas = useQuery({
    queryKey: ['admin', 'retiradas', 'PENDIENTE', 0],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/solicitudes-retirada', { params: { query: { estado: 'PENDIENTE', pagina: 0, tamano: 20 } } })),
  })
  const pendientesRetiradas = retiradas.data?.totalElementos ?? 0
  const contacto = useQuery({
    queryKey: ['admin', 'contacto', false, 0],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/contacto', { params: { query: { atendidos: false, pagina: 0, tamano: 20 } } })),
  })
  const pendientesContacto = contacto.data?.totalElementos ?? 0
  const secciones: { a: string; icono: ComponentType<{ className?: string }>; clave: string; aviso?: string }[] = [
    { a: '/admin/revision', icono: ShieldCheck, clave: 'revision', aviso: pendientes > 0 ? t('admin.pendientes', { count: pendientes }) : undefined },
    { a: '/admin/empresas', icono: Briefcase, clave: 'empresas', aviso: pendientesEmpresas > 0 ? t('admin.pendientesEmpresas', { count: pendientesEmpresas }) : undefined },
    { a: '/admin/retiradas', icono: Copyright, clave: 'retiradas', aviso: pendientesRetiradas > 0 ? t('admin.pendientes', { count: pendientesRetiradas }) : undefined },
    { a: '/admin/contacto', icono: Mail, clave: 'contacto', aviso: pendientesContacto > 0 ? t('admin.pendientes', { count: pendientesContacto }) : undefined },
    { a: '/admin/usuarios', icono: Users, clave: 'usuarios' },
    { a: '/admin/avisos', icono: Megaphone, clave: 'avisos' },
    { a: '/admin/oposiciones', icono: Building2, clave: 'oposiciones' },
    { a: '/admin/examenes', icono: ClipboardList, clave: 'examenes' },
    { a: '/admin/preguntas', icono: FileQuestion, clave: 'preguntas' },
    { a: '/admin/dificultad', icono: Gauge, clave: 'dificultad' },
    { a: '/admin/categorias', icono: Tags, clave: 'categorias' },
    { a: '/admin/normas', icono: Scale, clave: 'normas' },
    { a: '/admin/enlaces', icono: Link2, clave: 'enlaces' },
    { a: '/admin/paquetes', icono: Package, clave: 'paquetes' },
    { a: '/mis-preguntas', icono: BookMarked, clave: 'misPreguntas' },
  ]
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('admin.panel')}</h1>
      <ul className="grid gap-3 sm:grid-cols-2">
        {secciones.map(({ a, icono: Icono, clave, aviso }) => (
          <li key={a}>
            <Link to={a} className="flex h-full gap-3 rounded-tarjeta border border-borde bg-superficie p-4 shadow-tarjeta hover:border-marca/50">
              <Icono className="size-6 shrink-0 text-marca" />
              <span>
                <span className="block font-bold">{t(`admin.secciones.${clave}.titulo`)}</span>
                <span className="block text-sm text-texto-suave">{t(`admin.secciones.${clave}.texto`)}</span>
                {aviso && <span className="mt-1 inline-block rounded-full bg-fallo-suave px-2 py-0.5 text-xs font-semibold text-fallo">{aviso}</span>}
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  )
}
