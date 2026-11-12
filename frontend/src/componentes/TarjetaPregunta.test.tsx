import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { TarjetaPregunta } from './TarjetaPregunta'

const opciones = [
  { id: 10, texto: 'Primera' },
  { id: 20, texto: 'Segunda' },
  { id: 30, texto: 'Tercera' },
]

describe('TarjetaPregunta', () => {
  it('no permite corregir sin elegir y corrige por id, no por posición', async () => {
    const corregir = vi.fn().mockResolvedValue({ opcionCorrectaId: 20, explicacion: 'Porque sí' })
    render(<TarjetaPregunta enunciado="¿Cuál?" opciones={opciones} corregir={corregir} />)

    expect(screen.getByRole('button', { name: 'Elige una respuesta' })).toBeDisabled()

    await userEvent.click(screen.getByRole('radio', { name: /Segunda/ }))
    expect(screen.getByRole('radio', { name: /Segunda/ })).toHaveAttribute('aria-checked', 'true')

    await userEvent.click(screen.getByRole('button', { name: 'Corregir' }))
    expect(corregir).toHaveBeenCalledWith(20)
    expect(await screen.findByText('¡Correcta!')).toBeInTheDocument()
    expect(screen.getByText('Porque sí')).toBeInTheDocument()
    // Tras corregir no se puede cambiar la respuesta.
    expect(screen.getByRole('radio', { name: /Primera/ })).toBeDisabled()
  })

  it('marca el fallo y se maneja con teclado', async () => {
    const corregir = vi.fn().mockResolvedValue({ opcionCorrectaId: 30 })
    render(<TarjetaPregunta enunciado="¿Cuál?" opciones={opciones} corregir={corregir} />)

    await userEvent.keyboard('a')
    expect(screen.getByRole('radio', { name: /Primera/ })).toHaveAttribute('aria-checked', 'true')
    await userEvent.keyboard('{Enter}')

    expect(corregir).toHaveBeenCalledWith(10)
    expect(await screen.findByText('No es correcta')).toBeInTheDocument()
  })
})
