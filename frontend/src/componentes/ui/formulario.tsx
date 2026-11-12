import { ChevronLeft, ChevronRight, Trash2 } from 'lucide-react'
import { type ComponentProps, type ReactNode, useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ErrorApi } from '@/api/cliente'
import { useCatalogo } from '@/lib/catalogos'
import { Boton } from '@/componentes/ui/boton'
import { cn } from '@/lib/utils'

/** Clases comunes de los campos de texto, selectores y áreas. */
export const claseCampo =
  'block w-full rounded-xl border border-borde bg-superficie px-3 py-2 font-normal disabled:opacity-60 aria-[invalid=true]:border-fallo'

/** Etiqueta con su campo debajo y una ayuda opcional. */
export function Campo({
  etiqueta,
  ayuda,
  children,
  className,
}: {
  etiqueta: ReactNode
  ayuda?: ReactNode
  children: ReactNode
  className?: string
}) {
  // La ayuda va fuera de la etiqueta para que el nombre accesible del campo sea solo la etiqueta
  return (
    <div className={cn('space-y-1', className)}>
      <label className="block space-y-1 text-sm font-semibold">
        <span>{etiqueta}</span>
        {children}
      </label>
      {ayuda && <p className="text-xs font-normal text-texto-suave">{ayuda}</p>}
    </div>
  )
}

/** Campo de texto con el estilo común. */
export function Entrada({ className, ...props }: ComponentProps<'input'>) {
  return <input {...props} className={cn(claseCampo, 'h-10', className)} />
}

/** Área de texto con el estilo común. */
export function AreaTexto({ className, ...props }: ComponentProps<'textarea'>) {
  return <textarea {...props} className={cn(claseCampo, className)} />
}

/** Selector con el estilo común. */
export function Selector({ className, ...props }: ComponentProps<'select'>) {
  return <select {...props} className={cn(claseCampo, 'h-10', className)} />
}

/**
 * Error de una operación: el detalle del servidor y, si es de validación, el motivo de cada
 * campo. Si otra persona cambió el registro, lo explica.
 */
export function ErrorOperacion({ error }: { error: Error | null }) {
  const { t } = useTranslation()
  if (!error) return null
  const problema = error instanceof ErrorApi ? error.problema : undefined
  return (
    <div role="alert" className="rounded-xl bg-fallo-suave p-3 text-sm text-fallo">
      <p>{problema?.codigo === 'version-obsoleta' ? t('formulario.versionObsoleta') : error.message}</p>
      {problema?.errores && (
        <ul className="mt-1 list-disc pl-5">
          {problema.errores.map((e) => (
            <li key={e.campo + e.mensaje}>
              <span className="font-mono">{e.campo}</span>: {e.mensaje}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** Borrar en dos pasos: el primer clic pide confirmación en el propio botón. */
export function BotonEliminar({ alEliminar, deshabilitado }: { alEliminar: () => void; deshabilitado?: boolean }) {
  const { t } = useTranslation()
  const [confirmar, setConfirmar] = useState(false)
  return confirmar ? (
    <span className="inline-flex flex-wrap items-center gap-2">
      <Boton type="button" variante="peligro" tamano="sm" disabled={deshabilitado} onClick={alEliminar}>
        <Trash2 /> {t('formulario.confirmarEliminar')}
      </Boton>
      <Boton type="button" variante="fantasma" tamano="sm" onClick={() => setConfirmar(false)}>
        {t('formulario.cancelar')}
      </Boton>
    </span>
  ) : (
    <Boton type="button" variante="fantasma" tamano="sm" className="text-fallo" onClick={() => setConfirmar(true)}>
      <Trash2 /> {t('formulario.eliminar')}
    </Boton>
  )
}

/** Selector con los valores de un catálogo (por código). */
export function SelectorCatalogo({
  catalogo,
  valor,
  cambiar,
  vacio,
  ...props
}: { catalogo: string; valor: string; cambiar: (v: string) => void; vacio?: string } & Omit<
  ComponentProps<'select'>,
  'value' | 'onChange'
>) {
  const valores = useCatalogo(catalogo)
  return (
    <Selector value={valor} onChange={(e) => cambiar(e.target.value)} {...props}>
      {vacio !== undefined && <option value="">{vacio}</option>}
      {valores.data?.map((v) => (
        <option key={v.codigo} value={v.codigo}>
          {v.nombre}
        </option>
      ))}
    </Selector>
  )
}

/** Anterior / siguiente para listas paginadas. */
export function Paginador({
  pagina,
  totalPaginas,
  cambiar,
}: {
  pagina: number
  totalPaginas: number
  cambiar: (p: number) => void
}) {
  const { t } = useTranslation()
  if (totalPaginas <= 1) return null
  return (
    <nav aria-label={t('formulario.paginacion')} className="flex items-center justify-center gap-3 text-sm">
      <Boton variante="secundario" tamano="sm" disabled={pagina === 0} onClick={() => cambiar(pagina - 1)}>
        <ChevronLeft /> {t('formulario.anterior')}
      </Boton>
      <span className="tabular-nums text-texto-suave">
        {pagina + 1} / {totalPaginas}
      </span>
      <Boton variante="secundario" tamano="sm" disabled={pagina + 1 >= totalPaginas} onClick={() => cambiar(pagina + 1)}>
        {t('formulario.siguiente')} <ChevronRight />
      </Boton>
    </nav>
  )
}

/** Casilla de verificación con texto. */
export function Casilla({ etiqueta, ...props }: { etiqueta: ReactNode } & ComponentProps<'input'>) {
  const id = useId()
  return (
    <span className="inline-flex items-center gap-2 text-sm">
      <input id={id} type="checkbox" className="size-4 accent-[var(--marca)]" {...props} />
      <label htmlFor={id}>{etiqueta}</label>
    </span>
  )
}

/** Mensaje breve tras guardar (se oculta al volver a editar). */
export function Guardado({ visible }: { visible: boolean }) {
  const { t } = useTranslation()
  if (!visible) return null
  return (
    <p role="status" className="text-sm font-semibold text-acierto">
      {t('formulario.guardado')}
    </p>
  )
}
