import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { AdminUsuarios } from './Usuarios'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

const ana = {
  id: 7, nick: 'ana', estado: 'ACTIVO', roles: ['OPOSITOR'], telegram: true,
  ultimoAcceso: '2026-11-20T10:00:00Z', fechaCreacion: '2026-10-01T10:00:00Z', version: 3,
}
const jefa = { ...ana, id: 8, nick: 'jefa', roles: ['ADMINISTRADOR'] }

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <AdminUsuarios />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('AdminUsuarios', () => {
  afterEach(() => vi.restoreAllMocks())

  it('busca por nick y suspende con motivo; a un administrador no se le ofrece', async () => {
    const get = vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok({ contenido: [ana, jefa], totalPaginas: 1, totalElementos: 2 }))
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue({ response: new Response(null, { status: 204 }) } as never)
    pintar()

    expect(await screen.findByRole('heading', { name: '@ana' })).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Suspender' })).toHaveLength(1)

    await userEvent.type(screen.getByRole('searchbox', { name: 'Buscar por nick' }), 'an')
    await userEvent.click(screen.getByRole('button', { name: 'Buscar por nick' }))
    expect(get).toHaveBeenLastCalledWith('/api/v1/admin/usuarios', { params: { query: { texto: 'an', estado: undefined, pagina: 0, tamano: 20 } } })

    await userEvent.type(screen.getByRole('textbox', { name: 'Motivo (opcional)' }), 'Spam')
    await userEvent.click(screen.getByRole('button', { name: 'Suspender' }))
    expect(post).toHaveBeenCalledWith('/api/v1/admin/usuarios/{id}/suspension', {
      params: { path: { id: 7 } },
      body: { suspendido: true, version: 3, motivo: 'Spam' },
    })
  })
})
