import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { AdminAvisos } from './Avisos'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never
const aviso = {
  id: 9, texto: 'Mantenimiento el sábado', importante: false, fechaInicio: '2026-12-06T07:00:00Z',
  fechaFin: '2026-12-06T09:00:00Z', estado: 'PROGRAMADO', version: 1,
}

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <AdminAvisos />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('AdminAvisos', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista los avisos y crea uno nuevo entre dos fechas', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok({ contenido: [aviso], totalPaginas: 1, totalElementos: 1 }))
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok(aviso))
    pintar()

    expect(await screen.findByText('Mantenimiento el sábado')).toBeInTheDocument()
    expect(screen.getByText('Programado')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Nuevo aviso' }))
    await userEvent.type(screen.getByRole('textbox', { name: 'Texto' }), 'Servidor parado')
    const inicio = screen.getByLabelText('Se muestra desde')
    await userEvent.clear(inicio)
    await userEvent.type(inicio, '2026-12-06T08:00')
    await userEvent.type(screen.getByLabelText('Hasta'), '2026-12-06T10:00')
    await userEvent.click(screen.getByRole('checkbox', { name: /Importante/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Guardar' }))

    expect(post).toHaveBeenCalledWith('/api/v1/admin/avisos', {
      body: {
        texto: 'Servidor parado',
        importante: true,
        fechaInicio: new Date('2026-12-06T08:00').toISOString(),
        fechaFin: new Date('2026-12-06T10:00').toISOString(),
        version: undefined,
      },
    })
  })
})
