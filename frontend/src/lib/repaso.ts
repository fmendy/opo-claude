import type { TFunction } from 'i18next'
import type { components } from '@/api/esquema'
import type { Correccion } from '@/componentes/TarjetaPregunta'

type CorreccionApi = components['schemas']['Correccion']

/** Intervalos base de las cajas de Leitner 1 a 5 (días), como en el servidor. */
export const INTERVALOS_CAJA = [1, 3, 7, 14, 30]

/** Zona horaria del navegador para que «hoy» sea el día del usuario. */
export function zonaUsuario(): string | undefined {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone
  } catch {
    return undefined
  }
}

/**
 * Corrección del servidor para la tarjeta de pregunta, con una nota de cuándo vuelve la
 * pregunta al repaso (o de que no se guarda si no hay sesión).
 */
export function aCorreccion(c: CorreccionApi, t: TFunction): Correccion {
  const repaso = c.repaso
  return {
    opcionCorrectaId: c.opcionCorrectaId ?? null,
    explicacion: c.explicacion,
    fundamentos: (c.fundamentos ?? []).map((f) => ({ texto: [f.normaTitulo, f.articulo].filter(Boolean).join(', '), url: f.url })),
    nota: !c.guardada
      ? t('practicar.sinGuardar')
      : repaso
        ? t('repaso.vuelve', { count: repaso.intervaloDias ?? 1, caja: repaso.caja })
        : null,
  }
}
