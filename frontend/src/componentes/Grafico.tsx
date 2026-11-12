import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import * as echarts from 'echarts/core'
import { SVGRenderer } from 'echarts/renderers'
import { useEffect, useRef } from 'react'

// Solo las piezas que se usan: ECharts completo pesa mucho más.
echarts.use([LineChart, GridComponent, TooltipComponent, SVGRenderer])

export type OpcionesGrafico = echarts.EChartsCoreOption

/**
 * Gráfico de ECharts (renderizado SVG) que se ajusta al ancho de su contenedor.
 * `etiqueta` describe el gráfico a los lectores de pantalla; los datos deben estar
 * además disponibles en texto (tabla o lista) fuera del gráfico.
 */
export function Grafico({ opciones, etiqueta, className }: { opciones: OpcionesGrafico; etiqueta: string; className?: string }) {
  const ref = useRef<HTMLDivElement>(null)
  const instancia = useRef<echarts.ECharts | null>(null)

  useEffect(() => {
    const g = echarts.init(ref.current!, null, { renderer: 'svg' })
    instancia.current = g
    const observador = new ResizeObserver(() => g.resize())
    observador.observe(ref.current!)
    return () => {
      observador.disconnect()
      g.dispose()
      instancia.current = null
    }
  }, [])

  useEffect(() => {
    instancia.current?.setOption(opciones, true)
  }, [opciones])

  return <div ref={ref} role="img" aria-label={etiqueta} className={className} />
}
