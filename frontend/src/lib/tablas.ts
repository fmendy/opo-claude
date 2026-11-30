export type Bloque =
  | { tipo: 'parrafo'; texto: string }
  | { tipo: 'tabla'; filas: string[][] }
  | { tipo: 'imagen'; clave: string; texto: string }

/** Imagen del contenido citada en una línea propia: `![texto alternativo](imagen:clave)`. */
const IMAGEN = /^!\[([^\]]*)\]\(imagen:([a-z0-9][a-z0-9-]{0,99})\)$/

/** @returns la URL pública de una imagen del contenido */
export function urlImagen(clave: string): string {
  return `/api/v1/imagenes/${encodeURIComponent(clave)}`
}

/** Separa párrafos, tablas Markdown (`| a | b |`, con la fila `|---|` tras la cabecera) e imágenes. */
export function bloques(texto: string): Bloque[] {
  const resultado: Bloque[] = []
  let tabla: string[] = []
  let parrafo: string[] = []
  const cerrarTabla = () => {
    if (tabla.length === 0) return
    const filas = tabla
      .filter((l) => !/^\|[\s:|-]+\|?$/.test(l))
      .map((l) => l.replace(/^\|/, '').replace(/\|$/, '').split('|').map((c) => c.trim()))
    resultado.push({ tipo: 'tabla', filas })
    tabla = []
  }
  const cerrarParrafo = () => {
    if (parrafo.length === 0) return
    resultado.push({ tipo: 'parrafo', texto: parrafo.join('\n') })
    parrafo = []
  }
  for (const linea of texto.split('\n')) {
    const l = linea.trim()
    const imagen = IMAGEN.exec(l)
    if (imagen) {
      cerrarTabla()
      cerrarParrafo()
      resultado.push({ tipo: 'imagen', clave: imagen[2] ?? '', texto: imagen[1] ?? '' })
    } else if (l.startsWith('|')) {
      cerrarParrafo()
      tabla.push(l)
    } else {
      cerrarTabla()
      if (l === '') cerrarParrafo()
      else parrafo.push(linea)
    }
  }
  cerrarTabla()
  cerrarParrafo()
  return resultado
}
