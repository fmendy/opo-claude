/** Número con formato español (coma decimal, como mucho un decimal). */
export function formatear(n: number): string {
  return n.toLocaleString('es-ES', { maximumFractionDigits: 1 })
}
