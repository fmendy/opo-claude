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
    expect(corregir).toHaveBeenCalledWith(20, false)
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

    expect(corregir).toHaveBeenCalledWith(10, false)
    expect(await screen.findByText('No es correcta')).toBeInTheDocument()
  })

  it('permite dejarla en blanco', async () => {
    const corregir = vi.fn().mockResolvedValue({ opcionCorrectaId: 30 })
    render(<TarjetaPregunta enunciado="¿Cuál?" opciones={opciones} corregir={corregir} />)

    await userEvent.click(screen.getByRole('button', { name: 'Dejar en blanco' }))

    expect(corregir).toHaveBeenCalledWith(null, false)
    expect(await screen.findByText('En blanco')).toBeInTheDocument()
  })

  it('en desarrollo no hay opciones y muestra la orientación', async () => {
    const corregir = vi.fn().mockResolvedValue({ opcionCorrectaId: null, explicacion: 'Guion' })
    render(<TarjetaPregunta enunciado="Desarrolla" opciones={[]} tipo="DESARROLLO" corregir={corregir} />)

    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Ver orientación' }))

    expect(corregir).toHaveBeenCalledWith(null, false)
    expect(await screen.findByText('Guion')).toBeInTheDocument()
  })

  it('enlaza el fundamento legal al artículo del BOE (solo direcciones web)', async () => {
    const corregir = vi.fn().mockResolvedValue({
      opcionCorrectaId: 20,
      explicacion: 'Porque lo dice la Constitución',
      fundamentos: [
        { texto: 'Constitución Española, art. 1.3', url: 'https://www.boe.es/buscar/act.php?id=BOE-A-1978-31229#a1' },
        { texto: 'Enlace dudoso', url: 'javascript:alert(1)' },
      ],
    })
    render(<TarjetaPregunta enunciado="¿Cuál?" opciones={opciones} corregir={corregir} />)
    await userEvent.click(screen.getByRole('radio', { name: /Segunda/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Corregir' }))

    const enlace = await screen.findByRole('link', { name: /Constitución Española, art\. 1\.3/ })
    expect(enlace).toHaveAttribute('href', 'https://www.boe.es/buscar/act.php?id=BOE-A-1978-31229#a1')
    expect(enlace).toHaveAttribute('target', '_blank')
    expect(enlace.getAttribute('rel')).toContain('noopener')
    expect(screen.getByText(/Enlace dudoso/).closest('a')).toBeNull()
  })

  it('muestra el error si la corrección falla y deja reintentar', async () => {
    const corregir = vi.fn().mockRejectedValueOnce(new Error('Sin conexión')).mockResolvedValue({ opcionCorrectaId: 20 })
    render(<TarjetaPregunta enunciado="¿Cuál?" opciones={opciones} corregir={corregir} />)

    await userEvent.click(screen.getByRole('radio', { name: /Segunda/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Corregir' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Sin conexión')

    await userEvent.click(screen.getByRole('button', { name: 'Corregir' }))
    expect(await screen.findByText('¡Correcta!')).toBeInTheDocument()
  })

  it('envía la marca «Dudo» solo si se permite y avisa del acierto dudoso', async () => {
    const corregir = vi.fn().mockResolvedValue({ opcionCorrectaId: 20 })
    const { unmount } = render(<TarjetaPregunta enunciado="¿Cuál?" opciones={opciones} corregir={corregir} />)
    expect(screen.queryByRole('button', { name: /Dudo/ })).toBeNull()
    unmount()

    render(<TarjetaPregunta enunciado="¿Cuál?" opciones={opciones} corregir={corregir} permiteDudar />)
    const dudo = screen.getByRole('button', { name: /Dudo/ })
    await userEvent.click(dudo)
    expect(dudo).toHaveAttribute('aria-pressed', 'true')
    await userEvent.click(screen.getByRole('radio', { name: /Segunda/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Corregir' }))
    expect(corregir).toHaveBeenCalledWith(20, true)
    expect(await screen.findByText(/pero dudabas/)).toBeInTheDocument()
  })
})
