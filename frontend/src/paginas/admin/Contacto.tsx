import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Entrada, ErrorOperacion, Paginador } from '@/componentes/ui/formulario'
import { Tarjeta } from '@/componentes/ui/tarjeta'
import { CabeceraAdmin } from './CabeceraAdmin'

type Mensaje = components['schemas']['MensajeContactoDto']
const fecha = (iso?: string | null) => (iso ? new Date(iso).toLocaleString('es-ES', { dateStyle: 'medium', timeStyle: 'short' }) : '')

/** Bandeja de mensajes del formulario de contacto. */
export function AdminContacto() {
  const { t } = useTranslation()
  const [atendidos, setAtendidos] = useState(false)
  const [pagina, setPagina] = useState(0)
  const lista = useQuery({
    queryKey: ['admin', 'contacto', atendidos, pagina],
    queryFn: async () => exigir(await api.GET('/api/v1/admin/contacto', { params: { query: { atendidos, pagina, tamano: 20 } } })),
  })
  const mensajes = lista.data?.contenido ?? []
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <CabeceraAdmin titulo={t('adminContacto.titulo')} />
      <div role="group" aria-label={t('adminEmpresas.filtro')} className="flex flex-wrap gap-2">
        {[false, true].map((a) => (
          <Boton
            key={String(a)}
            tamano="sm"
            variante={a === atendidos ? 'principal' : 'secundario'}
            aria-pressed={a === atendidos}
            onClick={() => {
              setAtendidos(a)
              setPagina(0)
            }}
          >
            {a ? t('adminContacto.atendidos') : t('adminContacto.pendientes')}
          </Boton>
        ))}
      </div>
      <ErrorOperacion error={lista.error} />
      {lista.isPending ? (
        <div aria-busy="true" className="h-40 animate-pulse rounded-tarjeta bg-superficie-2" />
      ) : mensajes.length === 0 ? (
        <Tarjeta>{t('adminContacto.vacia')}</Tarjeta>
      ) : (
        <ul className="space-y-3">
          {mensajes.map((m) => (
            <li key={m.id}>
              <FichaMensaje mensaje={m} />
            </li>
          ))}
        </ul>
      )}
      <Paginador pagina={pagina} totalPaginas={lista.data?.totalPaginas ?? 0} cambiar={setPagina} />
    </div>
  )
}

function FichaMensaje({ mensaje: m }: { mensaje: Mensaje }) {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const [nota, setNota] = useState('')
  const atender = useMutation({
    mutationFn: async () => {
      // 204 sin cuerpo: solo hay que comprobar el error
      const r = await api.POST('/api/v1/admin/contacto/{id}/atender', { params: { path: { id: m.id! } }, body: { nota: nota.trim() || undefined } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => void cliente.invalidateQueries({ queryKey: ['admin', 'contacto'] }),
  })
  const remitente = [m.nombre, m.nick ? `@${m.nick}` : null].filter(Boolean).join(' · ') || t('adminContacto.anonimo')
  return (
    <Tarjeta className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <h2 className="font-bold">{m.asunto}</h2>
        <span className="text-xs text-texto-suave">{fecha(m.fechaCreacion)}</span>
      </div>
      <p className="text-sm">
        {remitente}
        {m.email && (
          <>
            {' · '}
            <a href={`mailto:${m.email}`} className="underline">
              {m.email}
            </a>
          </>
        )}
      </p>
      <p className="whitespace-pre-line rounded-xl bg-superficie-2 p-3 text-sm">{m.mensaje}</p>
      {m.atendido ? (
        <p className="text-sm text-texto-suave">
          {t('adminContacto.atendidoEl', { fecha: fecha(m.fechaAtencion) })}
          {m.nota && <> · {m.nota}</>}
        </p>
      ) : (
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            atender.mutate()
          }}
        >
          <Campo etiqueta={t('adminContacto.nota')} className="min-w-0 flex-1">
            <Entrada maxLength={1000} value={nota} onChange={(e) => setNota(e.target.value)} />
          </Campo>
          <Boton type="submit" variante="secundario" disabled={atender.isPending} className="mb-0.5">
            <Check /> {t('adminContacto.marcarAtendido')}
          </Boton>
        </form>
      )}
      <ErrorOperacion error={atender.error} />
    </Tarjeta>
  )
}
