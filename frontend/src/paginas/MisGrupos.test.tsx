import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { MisGrupos } from './MisGrupos'

const ok = (data: unknown, status = 200) => ({ data, response: new Response(null, { status }) }) as never

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <MisGrupos />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('MisGrupos', () => {
  afterEach(() => vi.restoreAllMocks())

  it('acepta una invitación y sale de un grupo tras confirmar', async () => {
    vi.spyOn(cliente.api, 'GET').mockImplementation(((ruta: string) =>
      Promise.resolve(
        ruta === '/api/v1/mis-grupos/examenes'
          ? ok([])
          : ruta === '/api/v1/invitaciones'
          ? ok([{ id: 5, grupoId: 2, grupoTitulo: 'Mañanas', empresaNombre: 'Academia Sol', estado: 'PENDIENTE' }])
          : ok([{ grupoId: 1, titulo: 'Tardes', empresaNombre: 'Academia Luna', desde: '2026-11-01T10:00:00Z' }]),
      )) as never)
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok({ grupoId: 2 }))
    const del = vi.spyOn(cliente.api, 'DELETE').mockResolvedValue(ok(undefined, 204))
    pintar()

    expect(await screen.findByText('Academia Sol te invita al grupo «Mañanas».')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Aceptar' }))
    expect(post).toHaveBeenCalledWith('/api/v1/invitaciones/{id}/aceptar', { params: { path: { id: 5 } } })

    expect(screen.getByText('Tardes')).toBeInTheDocument()
    expect(screen.getByText(/Academia Luna/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Salir del grupo' }))
    expect(del).not.toHaveBeenCalled()
    await userEvent.click(screen.getByRole('button', { name: 'Sí, salir' }))
    expect(del).toHaveBeenCalledWith('/api/v1/mis-grupos/{grupoId}', { params: { path: { grupoId: 1 } } })
  })

  it('muestra los exámenes asignados abiertos y deja practicar las favoritas del grupo', async () => {
    vi.spyOn(cliente.api, 'GET').mockImplementation(((ruta: string) =>
      Promise.resolve(
        ruta === '/api/v1/mis-grupos/examenes'
          ? ok([
              { id: 1, grupoId: 1, grupoTitulo: 'Tardes', empresaNombre: 'Academia Luna', plantillaId: 30, titulo: 'Simulacro 1', plazo: 'ABIERTA', cierre: '2026-12-01T10:00:00Z' },
              { id: 2, grupoId: 1, grupoTitulo: 'Tardes', empresaNombre: 'Academia Luna', plantillaId: 31, titulo: 'Simulacro 2', plazo: 'PROXIMA', apertura: '2026-12-05T10:00:00Z' },
            ])
          : ruta === '/api/v1/invitaciones'
            ? ok([])
            : ok([{ grupoId: 1, titulo: 'Tardes', empresaNombre: 'Academia Luna', favoritas: [{ id: 4, nombre: 'Leyes' }] }]),
      )) as never)
    pintar()

    expect(await screen.findByText('Simulacro 1')).toBeInTheDocument()
    // Solo el abierto se puede hacer
    expect(screen.getAllByRole('link', { name: 'Hacer el examen' })).toHaveLength(1)
    expect(screen.getByRole('link', { name: 'Hacer el examen' })).toHaveAttribute('href', '/examenes/plantillas/30')
    expect(screen.getByRole('link', { name: 'Practicar sus favoritas' })).toHaveAttribute('href', '/practicar?grupo=1')
  })
})
