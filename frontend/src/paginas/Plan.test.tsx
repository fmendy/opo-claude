import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import * as cliente from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { PlanEstudio, PlanesEstudio } from './Plan'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never
const tema = (temaId: number, numero: number, semana: number, completado = false) => ({
  temaId, numero, titulo: `Tema ${numero}`, semana, completado, respondidas: numero === 1 ? 10 : 0, aciertos: numero === 1 ? 7 : 0,
  // El tema 3 aún no tiene preguntas; el 2 tiene pocas
  preguntas: numero === 3 ? 0 : numero === 2 ? 4 : 20, vistas: numero === 1 ? 6 : 0,
})
const plan = {
  resumen: {
    id: 3, convocatoriaId: 1, convocatoriaTitulo: 'Convocatoria 2026', oposicionId: 2, oposicionTitulo: 'Administrativo',
    fechaInicio: '2026-11-30', fechaExamen: '2027-01-15', semanasRepaso: 1, semanas: 3, semanaActual: 2, diasParaExamen: 40,
    temas: 3, completados: 1, atrasados: 1, temasSemana: [tema(12, 2, 2)],
  },
  semanas: [
    { numero: 1, inicio: '2026-11-30', fin: '2026-12-06', repaso: false, temas: [tema(11, 1, 1, true), tema(13, 3, 1)] },
    { numero: 2, inicio: '2026-12-07', fin: '2026-12-13', repaso: false, temas: [tema(12, 2, 2)] },
    { numero: 3, inicio: '2026-12-14', fin: '2026-12-20', repaso: true, temas: [] },
  ],
}

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={['/plan/3']}>
        <Routes>
          <Route path="/plan/:id" element={<PlanEstudio />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('PlanEstudio', () => {
  afterEach(() => vi.restoreAllMocks())

  it('muestra las semanas, lo atrasado y marca un tema como estudiado', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok(plan))
    const put = vi.spyOn(cliente.api, 'PUT').mockResolvedValue(ok(plan))
    pintar()

    expect(await screen.findByText('Faltan 40 días')).toBeInTheDocument()
    expect(screen.getByText('1 de 3 temas estudiados')).toBeInTheDocument()
    expect(screen.getByText('1 tema de semanas pasadas sin estudiar')).toBeInTheDocument()
    expect(screen.getByText('Esta semana')).toBeInTheDocument()
    expect(screen.getByText('Has visto 6 de 20 preguntas · 70 % de acierto')).toBeInTheDocument()
    expect(screen.getByText('Has visto 0 de 4 preguntas · pocas preguntas todavía')).toBeInTheDocument()
    expect(screen.getByText('Aún sin preguntas')).toBeInTheDocument()
    expect(screen.getByRole('note')).toHaveTextContent('1 de los 3 temas del plan aún no tiene preguntas')
    expect(screen.getByText('Semana de repaso: vuelve a lo fallado y haz simulacros.')).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: 'Practicar los temas de la semana' })[0]).toHaveAttribute('href', '/practicar?oposicionId=2&temaId=11')

    await userEvent.click(screen.getByRole('checkbox', { name: 'Tema 3. Tema 3' }))
    expect(put).toHaveBeenCalledWith('/api/v1/planes-estudio/{id}/temas/{temaId}', expect.objectContaining({
      params: expect.objectContaining({ path: { id: 3, temaId: 13 } }),
      body: { completado: true },
    }))
  })

  it('borra un plan desde la lista, tras confirmar', async () => {
    useSesion.setState({ usuario: { id: 1, nick: 'ana', roles: ['OPOSITOR'] } })
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok([plan.resumen]))
    const borrar = vi.spyOn(cliente.api, 'DELETE').mockResolvedValue({ response: new Response(null, { status: 204 }) } as never)
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <PlanesEstudio />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(await screen.findByRole('link', { name: 'Ver el plan' })).toHaveAttribute('href', '/plan/3')
    await userEvent.click(screen.getByRole('button', { name: 'Eliminar' }))
    expect(borrar).not.toHaveBeenCalled()
    await userEvent.click(screen.getByRole('button', { name: 'Sí, eliminar' }))
    expect(borrar).toHaveBeenCalledWith('/api/v1/planes-estudio/{id}', { params: { path: { id: 3 } } })
    useSesion.setState({ usuario: null })
  })
})
