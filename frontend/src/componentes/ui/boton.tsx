import { cva, type VariantProps } from 'class-variance-authority'
import { Slot } from 'radix-ui'
import type { ComponentProps } from 'react'
import { cn } from '@/lib/utils'

const variantesBoton = cva(
  'inline-flex items-center justify-center gap-2 rounded-full font-semibold transition-colors disabled:pointer-events-none disabled:opacity-50 [&_svg]:size-5 [&_svg]:shrink-0',
  {
    variants: {
      variante: {
        principal: 'bg-marca text-marca-contraste hover:bg-marca-hover',
        acento: 'bg-acento text-acento-contraste hover:brightness-95',
        secundario: 'bg-superficie text-texto border border-borde hover:bg-superficie-2',
        fantasma: 'text-texto hover:bg-superficie-2',
        peligro: 'bg-fallo text-white hover:brightness-95',
      },
      tamano: {
        sm: 'h-9 px-4 text-sm',
        md: 'h-11 px-5 text-base',
        lg: 'h-14 px-7 text-lg',
        icono: 'size-11',
      },
    },
    defaultVariants: { variante: 'principal', tamano: 'md' },
  },
)

/** Propiedades del botón; con `comoHijo` se renderiza el hijo (p. ej. un enlace). */
export type PropsBoton = ComponentProps<'button'> & VariantProps<typeof variantesBoton> & { comoHijo?: boolean }

/** Botón base del sistema de diseño (patrón shadcn/ui sobre Radix). */
export function Boton({ className, variante, tamano, comoHijo = false, ...props }: PropsBoton) {
  const Comp = comoHijo ? Slot.Root : 'button'
  return <Comp className={cn(variantesBoton({ variante, tamano }), className)} {...props} />
}
