import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { AdminEmpresas } from './Empresas'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

const pendiente = {
  id: 3, nombre: 'Academia Sol', identificadorFiscal: 'B12345674', estado: 'PENDIENTE_VERIFICACION',
  fechaCreacion: '2026-11-10T10:00:00Z', miembros: [{ usuarioId: 7, nick: 'ana', rol: 'PROPIETARIO' }], version: 0,
}

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <AdminEmpresas />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('AdminEmpresas', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista las pendientes y las verifica o rechaza con motivo', async () => {
    const get = vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok({ contenido: [pendiente], totalPaginas: 1, totalElementos: 1 }))
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok(pendiente))
    pintar()

    expect(await screen.findByRole('heading', { name: 'Academia Sol' })).toBeInTheDocument()
    expect(screen.getByText(/propietario: ana/)).toBeInTheDocument()
    expect(get).toHaveBeenCalledWith('/api/v1/admin/empresas', {
      params: { query: { estado: 'PENDIENTE_VERIFICACION', pagina: 0, tamano: 20 } },
    })

    await userEvent.click(screen.getByRole('button', { name: 'Verificar' }))
    expect(post).toHaveBeenCalledWith('/api/v1/admin/empresas/{id}/verificar', { params: { path: { id: 3 } } })

    await userEvent.click(screen.getByRole('button', { name: 'Rechazar' }))
    await userEvent.type(screen.getByRole('textbox', { name: 'Motivo' }), 'No existe')
    await userEvent.click(screen.getByRole('button', { name: 'Rechazar' }))
    expect(post).toHaveBeenCalledWith('/api/v1/admin/empresas/{id}/rechazar', {
      params: { path: { id: 3 } },
      body: { motivo: 'No existe' },
    })

    await userEvent.click(screen.getByRole('button', { name: 'Suspendida' }))
    expect(get).toHaveBeenLastCalledWith('/api/v1/admin/empresas', { params: { query: { estado: 'SUSPENDIDA', pagina: 0, tamano: 20 } } })
  })
})
