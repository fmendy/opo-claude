import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { ListaGrupos } from './ListaGrupos'

const cifras = (respuestas: number, pct: number) => ({
  respuestas,
  aciertos: 0,
  fallos: 0,
  blancos: 0,
  porcentajeAcierto: pct,
})

const grupos = [
  { id: 1, nombre: 'Constitución', cifras: cifras(20, 80), media: { porcentajeAcierto: 65.5, usuarios: 9 } },
  { id: 2, nombre: 'Procedimiento', oposicionId: 7, cifras: cifras(12, 40) },
  { id: 3, nombre: 'Hacienda', cifras: cifras(2, 0) },
]

describe('ListaGrupos', () => {
  it('ordena de peor a mejor, aparta los poco fiables y enlaza a practicar ese tema', () => {
    render(
      <MemoryRouter>
        <ListaGrupos grupos={grupos} dimension="temas" />
      </MemoryRouter>,
    )
    const [fiables, pocas] = screen.getAllByRole('list')
    const filas = within(fiables!).getAllByRole('listitem')
    expect(filas.map((f) => f.textContent)).toEqual([
      expect.stringContaining('Procedimiento'),
      expect.stringContaining('Constitución'),
    ])
    expect(within(pocas!).getByText('Hacienda')).toBeInTheDocument()
    // Cifras en texto, no solo en la barra, y la media de usuarios con coma decimal
    expect(filas[1]).toHaveTextContent('80 % · 20 respuestas · media 65,5 %')
    expect(screen.getByText('Media de todos los usuarios')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Practicar Procedimiento' })).toHaveAttribute('href', '/practicar?oposicionId=7&temaId=2')
  })

  it('avisa cuando no hay nada que mostrar', () => {
    render(
      <MemoryRouter>
        <ListaGrupos grupos={[]} dimension="categorias" />
      </MemoryRouter>,
    )
    expect(screen.getByText(/no tienen nada asignado/)).toBeInTheDocument()
  })
})
