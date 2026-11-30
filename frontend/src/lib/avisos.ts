/** Avisos generales que el usuario ha cerrado en este navegador («id:versión»). */
const CLAVE = 'opo-avisos-cerrados'

/** Identificador de un aviso en una versión concreta: si la administración lo cambia, vuelve a salir. */
export const claveAviso = (a: { id?: number; version?: number }) => `${a.id}:${a.version}`

/** Avisos cerrados; vacío si el navegador no deja guardar (modo privado, almacenamiento bloqueado). */
export function leerCerrados(): string[] {
  try {
    const v: unknown = JSON.parse(localStorage.getItem(CLAVE) ?? '[]')
    return Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []
  } catch {
    return []
  }
}

/** Guarda los cerrados, quedándose solo con los que siguen vigentes para que la lista no crezca. */
export function guardarCerrados(cerrados: string[], vigentes: string[]) {
  try {
    localStorage.setItem(CLAVE, JSON.stringify(cerrados.filter((c) => vigentes.includes(c))))
  } catch {
    // Sin almacenamiento, el aviso queda cerrado solo hasta recargar
  }
}

/** Instante ISO → valor de un `<input type="datetime-local">` en la hora del navegador. */
export function aFechaLocal(iso: string | Date): string {
  const d = new Date(iso)
  const dos = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${dos(d.getMonth() + 1)}-${dos(d.getDate())}T${dos(d.getHours())}:${dos(d.getMinutes())}`
}

/** Valor de un `<input type="datetime-local">` (hora del navegador) → instante ISO en UTC. */
export const deFechaLocal = (local: string) => new Date(local).toISOString()
