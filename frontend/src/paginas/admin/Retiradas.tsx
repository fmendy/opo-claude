import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Ban, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Paginador } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'

type Solicitud = components['schemas']['SolicitudDto']
type Estado = 'PENDIENTE' | 'ACEPTADA' | 'RECHAZADA'
const ESTADOS: Estado[] = ['PENDIENTE', 'ACEPTADA', 'RECHAZADA']
const fecha = (iso?: string) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')

/** Solicitudes de retirada por derechos de autor (plan §6): aceptar retira la pregunta. */
export function AdminRetiradas() {
  const { t } = useTranslation()
  const [estado, setEstado] = useState<Estado>('PENDIENTE')
  const [pagina, setPagina] = useState(0)
  const lista = useQuery({
    queryKey: ['admin', 'retiradas', estado, pagina],
    queryFn: async () =>
      exigir(await api.GET('/api/v1/admin/solicitudes-retirada', { params: { query: { estado, pagina, tamano: 20 } } })),
  })
  const solicitudes = lista.data?.contenido ?? []
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('adminRetiradas.titulo')}</h1>
      <p className="text-texto-suave">{t('adminRetiradas.explicacion')}</p>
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
            {t(`adminRetiradas.estados.${e}`)}
          </Boton>
        ))}
      </div>
      <ErrorOperacion error={lista.error} />
      {lista.isPending ? (
        <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : solicitudes.length === 0 ? (
        <Tarjeta>{t('adminRetiradas.vacia')}</Tarjeta>
      ) : (
        <ul className="space-y-3">
          {solicitudes.map((s) => (
            <li key={s.id}>
              <Ficha solicitud={s} />
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function Ficha({ solicitud: s }: { solicitud: Solicitud }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [rechazando, setRechazando] = useState(false)
  const [nota, setNota] = useState('')
  const resolver = useMutation({
    mutationFn: async (aceptar: boolean) =>
      exigir(
        await api.POST('/api/v1/admin/solicitudes-retirada/{id}/resolver', {
          params: { path: { id: s.id! } },
          body: { aceptar, nota: nota.trim() || undefined },
        }),
      ),
    onSuccess: () => void cliente.invalidateQueries({ queryKey: ['admin', 'retiradas'] }),
  })
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <Link to={`/admin/preguntas/${s.preguntaId}`} className="min-w-0 font-bold text-marca underline">
          {t('adminRetiradas.pregunta', { id: s.preguntaId })}
        </Link>
        <Etiqueta>{t(`editor.estados.${s.estadoPregunta}`, { defaultValue: s.estadoPregunta })}</Etiqueta>
      </div>
      {s.enunciado && <p className="line-clamp-3 rounded-xl bg-superficie-2 p-3 text-sm">{s.enunciado}</p>}
      <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
        <dt className="text-texto-suave">{t('adminRetiradas.solicitante')}</dt>
        <dd>
          {s.nombre} · <a href={`mailto:${s.email}`} className="underline">{s.email}</a> · {t(`adminRetiradas.relaciones.${s.relacion}`)}
        </dd>
        <dt className="text-texto-suave">{t('retirada.obra')}</dt>
        <dd>{s.obra}</dd>
        <dt className="text-texto-suave">{t('adminRetiradas.fecha')}</dt>
        <dd>{fecha(s.fechaCreacion)}</dd>
      </dl>
      <p className="whitespace-pre-line text-sm">{s.descripcion}</p>
      {s.notaResolucion && (
        <p className="text-sm">
          <span className="font-semibold">{t('empresa.motivo')}:</span> {s.notaResolucion}
        </p>
      )}
      {s.estado === 'PENDIENTE' &&
        (rechazando ? (
          <form
            className="flex flex-wrap items-end gap-2"
            onSubmit={(e) => {
              e.preventDefault()
              resolver.mutate(false)
            }}
          >
            <Campo etiqueta={t('adminRetiradas.motivoRechazo')} className="min-w-0 flex-1">
              <Entrada required maxLength={1000} value={nota} onChange={(e) => setNota(e.target.value)} />
            </Campo>
            <Boton type="submit" variante="secundario" disabled={resolver.isPending || !nota.trim()} className="mb-0.5">
              <X /> {t('adminRetiradas.rechazar')}
            </Boton>
            <Boton type="button" variante="fantasma" onClick={() => setRechazando(false)} className="mb-0.5">
              {t('formulario.cancelar')}
            </Boton>
          </form>
        ) : (
          <div className="flex flex-wrap gap-2">
            <Boton tamano="sm" variante="peligro" disabled={resolver.isPending} onClick={() => resolver.mutate(true)}>
              <Ban /> {t('adminRetiradas.aceptar')}
            </Boton>
            <Boton tamano="sm" variante="secundario" onClick={() => setRechazando(true)}>
              <X /> {t('adminRetiradas.mantener')}
            </Boton>
          </div>
        ))}
      <ErrorOperacion error={resolver.error} />
    </Tarjeta>
  )
}
