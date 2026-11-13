import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AccionesPersonales } from './AccionesPersonales'

function responder(cuerpo: unknown) {
  return new Response(JSON.stringify(cuerpo), { status: 200, headers: { 'Content-Type': 'application/json' } })
}

function montar() {
  const cliente = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: Infinity } } })
  render(
    <QueryClientProvider client={cliente}>
      <AccionesPersonales preguntaId={7} inicial={{ marcada: false }} />
    </QueryClientProvider>,
  )
}

describe('AccionesPersonales', () => {
  afterEach(() => vi.restoreAllMocks())

  it('marca la pregunta y guarda una nota', async () => {
    const llamadas: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (entrada) => {
      const peticion = entrada as Request
      llamadas.push(`${peticion.method} ${new URL(peticion.url).pathname}`)
      if (peticion.url.endsWith('/marcador')) return responder({ marcada: true })
      const { texto } = (await peticion.json()) as { texto: string }
      return responder({ marcada: true, nota: texto })
    })
    montar()

    const marcar = screen.getByRole('button', { name: 'Marcar' })
    expect(marcar).toHaveAttribute('aria-pressed', 'false')
    await userEvent.click(marcar)
    expect(await screen.findByRole('button', { name: 'Marcada' })).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(screen.getByRole('button', { name: 'Añadir nota' }))
    await userEvent.type(screen.getByRole('textbox', { name: 'Tu nota' }), 'Es el artículo 57')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar' }))

    expect(await screen.findByText('Es el artículo 57')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Editar nota' })).toBeInTheDocument()
    expect(llamadas).toEqual(['PUT /api/v1/preguntas/7/marcador', 'PUT /api/v1/preguntas/7/nota'])
  })
})
