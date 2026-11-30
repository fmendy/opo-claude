import { render, screen } from '@testing-library/react'
import { ResultadoExamen } from './ResultadoExamen'

const base = { aciertos: 30, fallos: 6, blancos: 4, nota: 28, notaMaxima: 40, secciones: [] }

describe('ResultadoExamen', () => {
  it('dice si se habría superado el ejercicio y cuánto falta', () => {
    render(<ResultadoExamen resultado={{ ...base, notaMinima: 29.5, superado: false }} />)
    expect(screen.getByText('Con esta nota no habrías superado el ejercicio')).toBeInTheDocument()
    expect(screen.getByText(/La nota mínima publicada era 29,5; tú tienes 28\. Te faltan 1,5 puntos\./)).toBeInTheDocument()
  })

  it('con mínimos por partes los muestra en el desglose', () => {
    render(
      <ResultadoExamen
        resultado={{
          ...base,
          superado: true,
          secciones: [
            { seccionId: 1, titulo: 'Primera parte', evaluada: true, aciertos: 30, fallos: 0, blancos: 0, nota: 30, notaMinima: 25, superada: true },
            { seccionId: 2, titulo: 'Supuesto', evaluada: true, aciertos: 10, fallos: 0, blancos: 0, nota: 10, notaMinima: 8, superada: true },
          ],
        }}
      />,
    )
    expect(screen.getByText('Con esta nota habrías superado el ejercicio')).toBeInTheDocument()
    expect(screen.getByText('Primera parte: mínimo 25, tienes 30')).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Mínimo' })).toBeInTheDocument()
  })

  it('sin notas mínimas publicadas no dice nada', () => {
    render(<ResultadoExamen resultado={base} />)
    expect(screen.queryByText(/habrías superado/)).not.toBeInTheDocument()
  })
})
