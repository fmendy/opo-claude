import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MetadatosPregunta } from './MetadatosPregunta'

describe('MetadatosPregunta', () => {
  it('muestra tal cual una oposición y hasta tres temas o categorías', () => {
    render(
      <MetadatosPregunta
        metadatos={{ oposiciones: ['Auxiliar'], temas: ['T1', 'T2', 'T3'], categorias: ['Constitucional'] }}
      />,
    )
    expect(screen.getByText('Auxiliar')).toBeInTheDocument()
    expect(screen.getByText('T3')).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('agrupa varias oposiciones y más de tres temas, y los muestra al pulsar o al pasar el ratón', async () => {
    render(
      <MetadatosPregunta
        metadatos={{ oposiciones: ['Auxiliar', 'Administrativo'], temas: ['T1', 'T2', 'T3', 'T4'], categorias: ['C1'] }}
      />,
    )
    expect(screen.queryByText('Administrativo')).not.toBeInTheDocument()
    expect(screen.queryByText('T4')).not.toBeInTheDocument()
    expect(screen.getByText('C1')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /2 oposiciones/ }))
    expect(await screen.findByText('Administrativo')).toBeInTheDocument()
    await userEvent.keyboard('{Escape}')

    await userEvent.hover(screen.getByRole('button', { name: /4 temas/ }))
    expect(await screen.findByText('T4')).toBeInTheDocument()
  })

  it('no pinta nada sin datos', () => {
    const { container } = render(<MetadatosPregunta metadatos={{}} />)
    expect(container).toBeEmptyDOMElement()
  })
})
