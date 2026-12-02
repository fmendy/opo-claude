import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { ElegirMotivo } from './ElegirMotivo'

describe('ElegirMotivo', () => {
  afterEach(() => vi.restoreAllMocks())

  it('anota el motivo del fallo y deja cambiarlo', async () => {
    const put = vi.spyOn(cliente.api, 'PUT').mockResolvedValue({ data: undefined, response: new Response(null, { status: 204 }) } as never)
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <ElegirMotivo preguntaId={7} />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    await userEvent.click(screen.getByRole('button', { name: 'Despiste' }))
    expect(put).toHaveBeenCalledWith('/api/v1/preguntas/{id}/motivo-fallo', { params: { path: { id: 7 } }, body: { motivo: 'DESPISTE' } })
    expect(await screen.findByRole('button', { name: 'Despiste' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('link', { name: 'Ver el cuaderno' })).toHaveAttribute('href', '/repaso/errores')

    await userEvent.click(screen.getByRole('button', { name: 'Leí mal' }))
    expect(await screen.findByRole('button', { name: 'Leí mal' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Despiste' })).toHaveAttribute('aria-pressed', 'false')
  })
})
