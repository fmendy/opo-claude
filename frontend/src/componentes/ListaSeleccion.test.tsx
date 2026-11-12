import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { ListaSeleccion } from './ListaSeleccion'

const temas = Array.from({ length: 12 }, (_, i) => ({
  id: i + 1,
  nombre: i === 0 ? '1. La Constitución Española' : `${i + 1}. Tema número ${i + 1}`,
  grupo: i < 6 ? 'I. Organización pública' : 'II. Ofimática',
}))

function Prueba() {
  const [elegidos, setElegidos] = useState<number[]>([])
  return <ListaSeleccion titulo="Temas" elementos={temas} elegidos={elegidos} cambiar={setElegidos} />
}

describe('ListaSeleccion', () => {
  it('plegada ocupa una línea; abierta busca sin tildes, agrupa y cuenta los elegidos', async () => {
    render(<Prueba />)
    const cabecera = screen.getByRole('button', { name: /Temas/ })
    expect(cabecera).toHaveTextContent('Todos')
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()

    await userEvent.click(cabecera)
    expect(screen.getByRole('group', { name: 'II. Ofimática' })).toBeInTheDocument()
    expect(screen.getAllByRole('checkbox')).toHaveLength(12)

    await userEvent.type(screen.getByLabelText('Buscar en Temas'), 'constitucion')
    expect(screen.getAllByRole('checkbox')).toHaveLength(1)
    await userEvent.click(screen.getByRole('checkbox', { name: /Constitución/ }))
    expect(cabecera).toHaveTextContent('1. La Constitución Española')

    await userEvent.clear(screen.getByLabelText('Buscar en Temas'))
    await userEvent.click(screen.getByRole('checkbox', { name: /Tema número 8/ }))
    expect(cabecera).toHaveTextContent('2 elegidos')

    await userEvent.click(screen.getByRole('button', { name: 'Quitar todos' }))
    expect(cabecera).toHaveTextContent('Todos')
  })
})
