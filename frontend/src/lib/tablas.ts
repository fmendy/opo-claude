export type Bloque = { tipo: 'parrafo'; texto: string } | { tipo: 'tabla'; filas: string[][] }

/** Separa párrafos y tablas Markdown (`| a | b |`, con la fila `|---|` tras la cabecera). */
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
    if (l.startsWith('|')) {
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
