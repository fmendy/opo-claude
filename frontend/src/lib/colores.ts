import { useEffect, useState } from 'react'

/**
 * Convierte un token de color CSS (definido en oklch) a rgb: ECharts no entiende oklch al
 * calcular los colores de resaltado. El navegador lo resuelve pintando un píxel.
 */
function colorToken(nombre: string): string {
  const valor = getComputedStyle(document.documentElement).getPropertyValue(`--${nombre}`).trim()
  const lienzo = document.createElement('canvas')
  lienzo.width = lienzo.height = 1
  const ctx = lienzo.getContext('2d', { willReadFrequently: true })
  if (!ctx || !valor) return valor || '#888'
  ctx.fillStyle = valor
  ctx.fillRect(0, 0, 1, 1)
  const [r, g, b] = ctx.getImageData(0, 0, 1, 1).data
  return `rgb(${r}, ${g}, ${b})`
}

/** Colores del tema para los gráficos. */
export interface ColoresGrafico {
  marca: string
  texto: string
  textoSuave: string
  borde: string
  superficie: string
}

function leerColores(): ColoresGrafico {
  return {
    marca: colorToken('marca'),
    texto: colorToken('texto'),
    textoSuave: colorToken('texto-suave'),
    borde: colorToken('borde'),
    superficie: colorToken('superficie'),
  }
}

/** Colores del tema actual; cambian al activar o desactivar el modo oscuro. */
export function useColoresGrafico(): ColoresGrafico {
  const [colores, setColores] = useState(leerColores)
  useEffect(() => {
    const observador = new MutationObserver(() => setColores(leerColores()))
    observador.observe(document.documentElement, { attributes: true, attributeFilter: ['class'] })
    return () => observador.disconnect()
  }, [])
  return colores
}
