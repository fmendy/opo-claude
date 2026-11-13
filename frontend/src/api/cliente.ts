import createClient from 'openapi-fetch'
import { useSesion } from '@/auth/sesion'
import type { paths } from './esquema'

/** Error de la API en formato RFC 9457 (application/problem+json). */
export interface Problema {
  type?: string
  title?: string
  status?: number
  detail?: string
  codigo?: string
  errores?: { campo: string; mensaje: string }[]
}

/** Excepción lanzada por {@link exigir} con el problema devuelto por el servidor. */
export class ErrorApi extends Error {
  readonly problema: Problema
  readonly estado: number
  constructor(estado: number, problema: Problema) {
    super(problema.detail ?? `Error ${estado}`)
    this.estado = estado
    this.problema = problema
  }
}

let refrescoEnCurso: Promise<boolean> | null = null

/** Rota el token de refresco una sola vez aunque fallen varias peticiones a la vez. */
export async function refrescarSesion(): Promise<boolean> {
  const { tokenRefresco, iniciar, cerrar } = useSesion.getState()
  if (!tokenRefresco) return false
  refrescoEnCurso ??= (async () => {
    try {
      const r = await fetch('/api/v1/auth/refrescar', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'X-Origen-Cliente': 'WEB' },
        body: JSON.stringify({ tokenRefresco }),
      })
      if (!r.ok) {
        cerrar()
        return false
      }
      const datos = (await r.json()) as { tokenAcceso: string; tokenRefresco: string }
      iniciar(datos.tokenAcceso, datos.tokenRefresco)
      return true
    } finally {
      refrescoEnCurso = null
    }
  })()
  return refrescoEnCurso
}

function conCabeceras(peticion: Request): Request {
  const r = new Request(peticion)
  const { tokenAcceso } = useSesion.getState()
  if (tokenAcceso) r.headers.set('Authorization', `Bearer ${tokenAcceso}`)
  r.headers.set('X-Origen-Cliente', 'WEB')
  return r
}

/**
 * fetch con sesión: añade el JWT y, si el servidor responde 401 teniendo token de
 * refresco, renueva la sesión y repite la petición una vez.
 */
async function fetchConSesion(peticion: Request): Promise<Response> {
  const copia = peticion.clone()
  const tieneSesion = useSesion.getState().tokenAcceso !== null || useSesion.getState().tokenRefresco !== null
  let respuesta = await fetch(conCabeceras(peticion))
  const esAuth = new URL(peticion.url).pathname.startsWith('/api/v1/auth/')
  if (respuesta.status === 401 && tieneSesion && !esAuth && (await refrescarSesion())) {
    respuesta = await fetch(conCabeceras(copia))
  }
  return respuesta
}

/** Cliente tipado de la API, generado a partir del contrato OpenAPI del backend. */
export const api = createClient<paths>({ baseUrl: window.location.origin, fetch: fetchConSesion })

/** Devuelve los datos de una llamada de openapi-fetch o lanza {@link ErrorApi}. */
export function exigir<T>(resultado: { data?: T; error?: unknown; response: Response }): T {
  if (resultado.error !== undefined || resultado.data === undefined) {
    throw new ErrorApi(resultado.response.status, (resultado.error ?? {}) as Problema)
  }
  return resultado.data
}

/** Intenta recuperar la sesión al cargar la aplicación (el JWT no se persiste). */
export async function restaurarSesion() {
  const { tokenAcceso, tokenRefresco } = useSesion.getState()
  if (!tokenAcceso && tokenRefresco) await refrescarSesion()
}

async function problemaDe(r: Response): Promise<Problema> {
  try {
    return (await r.json()) as Problema
  } catch {
    return { detail: `Error ${r.status}` }
  }
}

/**
 * Sube un fichero (multipart) con la sesión. Va aparte del cliente tipado para que el
 * navegador ponga la cabecera multipart con su separador.
 */
export async function subirFichero<T>(
  ruta: string,
  campo: string,
  fichero: File,
  /** Otros campos del formulario; las listas se envían repitiendo el campo. */
  campos: Record<string, string | number | number[] | undefined> = {},
): Promise<T> {
  const datos = new FormData()
  datos.append(campo, fichero)
  for (const [nombre, valor] of Object.entries(campos)) {
    const valores = Array.isArray(valor) ? valor : valor === undefined || valor === '' ? [] : [valor]
    for (const v of valores) datos.append(nombre, String(v))
  }
  const r = await fetchConSesion(new Request(new URL(ruta, window.location.origin), { method: 'POST', body: datos }))
  if (!r.ok) throw new ErrorApi(r.status, await problemaDe(r))
  return (await r.json()) as T
}

/** Descarga un fichero protegido (con la sesión) y lo guarda con el nombre indicado. */
export async function descargarFichero(ruta: string, nombre: string): Promise<void> {
  const r = await fetchConSesion(new Request(new URL(ruta, window.location.origin)))
  if (!r.ok) throw new ErrorApi(r.status, await problemaDe(r))
  const url = URL.createObjectURL(await r.blob())
  const enlace = document.createElement('a')
  enlace.href = url
  enlace.download = nombre
  enlace.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
