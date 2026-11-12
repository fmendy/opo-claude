import type { ComponentProps } from 'react'
import { cn } from '@/lib/utils'

/** Contenedor con fondo de superficie, borde y sombra suave. */
export function Tarjeta({ className, ...props }: ComponentProps<'div'>) {
  return (
    <div
      className={cn('rounded-tarjeta border border-borde bg-superficie p-5 shadow-tarjeta sm:p-6', className)}
      {...props}
    />
  )
}

/** Etiqueta pequeña para metadatos (nivel, tema, categoría...). */
export function Etiqueta({ className, ...props }: ComponentProps<'span'>) {
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-full bg-marca-suave px-2.5 py-0.5 text-xs font-semibold text-texto',
        className,
      )}
      {...props}
    />
  )
}
