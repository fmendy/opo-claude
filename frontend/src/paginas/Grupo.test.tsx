import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import * as cliente from '@/api/cliente'
import { FichaGrupo } from './Grupo'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

const grupo = { id: 4, empresaId: 1, titulo: 'Mañanas', activo: true, miembros: 1, invitacionesPendientes: 1, version: 0 }

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={['/grupos/4']}>
        <Routes>
          <Route path="/grupos/:id" element={<FichaGrupo />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('FichaGrupo', () => {
  afterEach(() => vi.restoreAllMocks())

  it('muestra alumnos e invitaciones e invita por nick', async () => {
    vi.spyOn(cliente.api, 'GET').mockImplementation(((ruta: string) => {
      if (ruta === '/api/v1/grupos/{id}') return Promise.resolve(ok(grupo))
      if (ruta === '/api/v1/grupos/{id}/miembros') return Promise.resolve(ok([{ usuarioId: 9, nick: 'ana', desde: '2026-11-01T10:00:00Z' }]))
      if (ruta === '/api/v1/grupos/{id}/invitaciones')
        return Promise.resolve(ok([{ id: 3, grupoId: 4, nick: 'luis', estado: 'PENDIENTE', fechaCreacion: '2026-11-02T10:00:00Z' }]))
      if (ruta === '/api/v1/oposiciones' || ruta === '/api/v1/grupos/{id}/estadisticas') return Promise.resolve(ok({ contenido: [] }))
      return Promise.resolve(ok([]))
    }) as never)
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok({ id: 6 }))
    pintar()

    expect(await screen.findByRole('heading', { name: 'Mañanas' })).toBeInTheDocument()
    expect(await screen.findByText('ana')).toBeInTheDocument()
    expect(await screen.findByText('luis')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Retirar' })).toBeInTheDocument()

    await userEvent.type(screen.getByRole('textbox', { name: 'Nick del opositor' }), 'marta')
    await userEvent.click(screen.getByRole('button', { name: 'Invitar' }))
    expect(post).toHaveBeenCalledWith('/api/v1/grupos/{id}/invitaciones', { params: { path: { id: 4 } }, body: { nick: 'marta' } })
  })
})
