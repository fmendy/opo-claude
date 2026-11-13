import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Ban, Check, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Paginador } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { COLOR_ESTADO, type Empresa, type EstadoEmpresa } from '@/lib/empresas'
import { cn } from '@/lib/utils'

const ESTADOS: EstadoEmpresa[] = ['PENDIENTE_VERIFICACION', 'VERIFICADA', 'RECHAZADA', 'SUSPENDIDA']
const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleDateString('es-ES', { dateStyle: 'medium' }) : '')

/** Verificación de empresas (plan §5): las pendientes primero, por antigüedad. */
export function AdminEmpresas() {
  const { t } = useTranslation()
  const [estado, setEstado] = useState<EstadoEmpresa>('PENDIENTE_VERIFICACION')
  const [pagina, setPagina] = useState(0)
  const lista = useQuery({
    queryKey: ['admin', 'empresas', estado, pagina],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/empresas', { params: { query: { estado, pagina, tamano: 20 } } })),
  })
  const empresas = lista.data?.contenido ?? []

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('adminEmpresas.titulo')}</h1>
      <p className="text-texto-suave">{t('adminEmpresas.explicacion')}</p>
      <div role="group" aria-label={t('adminEmpresas.filtro')} className="flex flex-wrap gap-2">
        {ESTADOS.map((e) => (
          <Boton
            key={e}
            tamano="sm"
            variante={e === estado ? 'principal' : 'secundario'}
            aria-pressed={e === estado}
            onClick={() => {
              setEstado(e)
              setPagina(0)
            }}
          >
            {t(`empresa.estados.${e}`)}
          </Boton>
        ))}
      </div>
      <ErrorOperacion error={lista.error} />
      {lista.isPending ? (
        <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : empresas.length === 0 ? (
        <Tarjeta>{t('adminEmpresas.vacia')}</Tarjeta>
      ) : (
        <ul className="space-y-3">
          {empresas.map((e) => (
            <li key={e.id}>
              <FichaEmpresa empresa={e} />
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function FichaEmpresa({ empresa }: { empresa: Empresa }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [accion, setAccion] = useState<'rechazar' | 'suspender' | null>(null)
  const [motivo, setMotivo] = useState('')
  const estado = empresa.estado as EstadoEmpresa
  const id = empresa.id!
  const cambiar = useMutation({
    mutationFn: async (a: 'verificar' | 'rechazar' | 'suspender') => {
      const path = { id }
      if (a === 'verificar') return exigir(await api.POST('/api/v1/admin/empresas/{id}/verificar', { params: { path } }))
      const body = { motivo: motivo.trim() }
      return a === 'rechazar'
        ? exigir(await api.POST('/api/v1/admin/empresas/{id}/rechazar', { params: { path }, body }))
        : exigir(await api.POST('/api/v1/admin/empresas/{id}/suspender', { params: { path }, body }))
    },
    onSuccess: () => {
      setAccion(null)
      setMotivo('')
      void cliente.invalidateQueries({ queryKey: ['admin', 'empresas'] })
    },
  })
  const propietario = empresa.miembros?.find((m) => m.rol === 'PROPIETARIO')

  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0">
          <h2 className="text-lg font-bold">{empresa.nombre}</h2>
          <p className="text-sm text-texto-suave">
            {t('empresa.nif')}: <span className="font-mono">{empresa.identificadorFiscal}</span> ·{' '}
            {t('empresa.solicitada', { fecha: fecha(empresa.fechaCreacion) })}
            {propietario && <> · {t('adminEmpresas.propietario', { nick: propietario.nick })}</>}
          </p>
        </div>
        <Etiqueta className={cn(COLOR_ESTADO[estado])}>{t(`empresa.estados.${estado}`)}</Etiqueta>
      </div>
      {empresa.descripcion && <p className="whitespace-pre-line text-sm">{empresa.descripcion}</p>}
      {empresa.motivoEstado && (
        <p className="text-sm">
          <span className="font-semibold">{t('empresa.motivo')}:</span> {empresa.motivoEstado}
        </p>
      )}

      {accion ? (
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            cambiar.mutate(accion)
          }}
        >
          <Campo etiqueta={t('adminEmpresas.motivo')} ayuda={t('adminEmpresas.ayudaMotivo')} className="min-w-0 flex-1">
            <Entrada required maxLength={500} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
          </Campo>
          <div className="mb-5 flex gap-2">
            <Boton type="submit" variante="peligro" disabled={cambiar.isPending || !motivo.trim()}>
              {t(`adminEmpresas.${accion}`)}
            </Boton>
            <Boton type="button" variante="fantasma" onClick={() => setAccion(null)}>
              {t('formulario.cancelar')}
            </Boton>
          </div>
        </form>
      ) : (
        <div className="flex flex-wrap gap-2">
          {(estado === 'PENDIENTE_VERIFICACION' || estado === 'SUSPENDIDA') && (
            <Boton tamano="sm" disabled={cambiar.isPending} onClick={() => cambiar.mutate('verificar')}>
              <Check /> {estado === 'SUSPENDIDA' ? t('adminEmpresas.reactivar') : t('adminEmpresas.verificar')}
            </Boton>
          )}
          {estado === 'PENDIENTE_VERIFICACION' && (
            <Boton tamano="sm" variante="secundario" onClick={() => setAccion('rechazar')}>
              <X /> {t('adminEmpresas.rechazar')}
            </Boton>
          )}
          {estado === 'VERIFICADA' && (
            <Boton tamano="sm" variante="secundario" onClick={() => setAccion('suspender')}>
              <Ban /> {t('adminEmpresas.suspender')}
            </Boton>
          )}
        </div>
      )}
      <ErrorOperacion error={cambiar.error} />
    </Tarjeta>
  )
}
