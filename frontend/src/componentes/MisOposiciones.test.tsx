import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as cliente from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { BotonMiOposicion } from './MisOposiciones'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

describe('BotonMiOposicion', () => {
  beforeEach(() => useSesion.setState({ usuario: { id: 1, nick: 'ana', roles: ['OPOSITOR'] } }))
  afterEach(() => {
    vi.restoreAllMocks()
    useSesion.setState({ usuario: null })
  })

  it('añade la oposición a las que prepara el usuario sin quitar las demás', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok([{ id: 4, titulo: 'Auxiliar', nivel: 'C2' }]))
    const put = vi.spyOn(cliente.api, 'PUT').mockResolvedValue(ok([]))
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={qc}>
        <BotonMiOposicion oposicionId={7} />
      </QueryClientProvider>,
    )
    await userEvent.click(await screen.findByRole('button', { name: 'La preparo' }))
    expect(put).toHaveBeenCalledWith('/api/v1/mis-oposiciones', { body: { oposicionIds: [4, 7] } })
  })
})
