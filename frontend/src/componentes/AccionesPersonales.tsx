import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bookmark, BookmarkCheck, NotebookPen } from 'lucide-react'
import { useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, exigir } from '@/api/cliente'
import type { components } from '@/api/esquema'
import { Boton } from '@/componentes/ui/boton'
import { AreaTexto, ErrorOperacion } from '@/componentes/ui/formulario'

type EstadoPersonal = components['schemas']['EstadoPersonal']

const MAXIMO_NOTA = 4000

/**
 * Marcador y nota personal de una pregunta (plan §7.5). Solo los ve el usuario. Con
 * {@code inicial} no se pide el estado al servidor (listas que ya lo traen).
 */
export function AccionesPersonales({ preguntaId, inicial }: { preguntaId: number; inicial?: EstadoPersonal }) {
  const { t } = useTranslation()
  const id = useId()
  const cliente = useQueryClient()
  const clave = ['personal', preguntaId]
  const estado = useQuery({
    queryKey: clave,
    initialData: inicial,
    queryFn: async () => exigir(await api.GET('/api/v1/preguntas/{id}/personal', { params: { path: { id: preguntaId } } })),
  })
  const [editando, setEditando] = useState(false)
  const [texto, setTexto] = useState('')

  const actualizar = (e: EstadoPersonal) => {
    cliente.setQueryData(clave, e)
    void cliente.invalidateQueries({ queryKey: ['guardadas'] })
    void cliente.invalidateQueries({ queryKey: ['repaso', 'hoy'] })
  }
  const marcar = useMutation({
    mutationFn: async (marcar: boolean) =>
      exigir(
        marcar
          ? await api.PUT('/api/v1/preguntas/{id}/marcador', { params: { path: { id: preguntaId } } })
          : await api.DELETE('/api/v1/preguntas/{id}/marcador', { params: { path: { id: preguntaId } } }),
      ),
    onSuccess: actualizar,
  })
  const guardar = useMutation({
    mutationFn: async (nuevo: string) =>
      exigir(await api.PUT('/api/v1/preguntas/{id}/nota', { params: { path: { id: preguntaId } }, body: { texto: nuevo } })),
    onSuccess: (e) => {
      actualizar(e)
      setEditando(false)
    },
  })

  const marcada = estado.data?.marcada ?? false
  const nota = estado.data?.nota ?? null

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap gap-2">
        <Boton
          variante="secundario"
          tamano="sm"
          aria-pressed={marcada}
          disabled={estado.isPending || marcar.isPending}
          onClick={() => marcar.mutate(!marcada)}
          className={marcada ? 'border-marca bg-marca-suave' : undefined}
        >
          {marcada ? <BookmarkCheck /> : <Bookmark />} {marcada ? t('personal.marcada') : t('personal.marcar')}
        </Boton>
        {!editando && (
          <Boton
            variante="secundario"
            tamano="sm"
            disabled={estado.isPending}
            aria-expanded={false}
            aria-controls={`${id}-nota`}
            onClick={() => {
              setTexto(nota ?? '')
              setEditando(true)
            }}
          >
            <NotebookPen /> {nota ? t('personal.editarNota') : t('personal.anadirNota')}
          </Boton>
        )}
      </div>
      {nota && !editando && (
        <div className="rounded-xl bg-acento/10 px-3 py-2 text-sm">
          <p className="text-xs font-semibold text-texto-suave">{t('personal.tuNota')}</p>
          <p className="whitespace-pre-line">{nota}</p>
        </div>
      )}
      {editando && (
        <form
          id={`${id}-nota`}
          className="space-y-2"
          onSubmit={(e) => {
            e.preventDefault()
            guardar.mutate(texto)
          }}
        >
          <label className="block text-sm font-semibold">
            {t('personal.tuNota')}
            <AreaTexto
              autoFocus
              rows={3}
              maxLength={MAXIMO_NOTA}
              value={texto}
              onChange={(e) => setTexto(e.target.value)}
              className="mt-1"
              placeholder={t('personal.ejemploNota')}
            />
          </label>
          <div className="flex flex-wrap items-center gap-2">
            <Boton type="submit" tamano="sm" disabled={guardar.isPending}>
              {t('formulario.guardar')}
            </Boton>
            {nota && (
              <Boton type="button" variante="fantasma" tamano="sm" disabled={guardar.isPending} onClick={() => guardar.mutate('')}>
                {t('personal.borrarNota')}
              </Boton>
            )}
            <Boton type="button" variante="fantasma" tamano="sm" onClick={() => setEditando(false)}>
              {t('formulario.cancelar')}
            </Boton>
            <span className="ml-auto text-xs text-texto-suave">
              {texto.length} / {MAXIMO_NOTA}
            </span>
          </div>
        </form>
      )}
      <ErrorOperacion error={marcar.error ?? guardar.error ?? estado.error} />
    </div>
  )
}
