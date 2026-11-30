import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as cliente from '@/api/cliente'
import { AvisosGenerales } from './AvisosGenerales'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never
const mantenimiento = { id: 4, texto: 'Mantenimiento el sábado', importante: true, fechaInicio: '2026-12-01T00:00:00Z', fechaFin: '2026-12-07T00:00:00Z', version: 0 }
const convocatoria = { id: 5, texto: 'Nueva convocatoria publicada', importante: false, fechaInicio: '2026-12-01T00:00:00Z', fechaFin: '2026-12-07T00:00:00Z', version: 2 }

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <AvisosGenerales />
    </QueryClientProvider>,
  )
}

describe('AvisosGenerales', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => vi.restoreAllMocks())

  it('muestra los vigentes y recuerda los cerrados hasta que cambian', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok([mantenimiento, convocatoria]))
    const { unmount } = pintar()

    const region = await screen.findByRole('region', { name: 'Avisos' })
    expect(region).toHaveTextContent('Importante: Mantenimiento el sábado')
    expect(region).toHaveTextContent('Nueva convocatoria publicada')

    await userEvent.click(screen.getAllByRole('button', { name: 'Cerrar aviso' })[0]!)
    expect(screen.queryByText('Mantenimiento el sábado')).not.toBeInTheDocument()
    unmount()

    // Al volver sigue cerrado; si la administración lo cambia (otra versión), vuelve a salir
    pintar()
    expect(await screen.findByText('Nueva convocatoria publicada')).toBeInTheDocument()
    expect(screen.queryByText('Mantenimiento el sábado')).not.toBeInTheDocument()
  })

  it('no pinta nada sin avisos', async () => {
    const get = vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok([]))
    pintar()
    await vi.waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/avisos'))
    expect(screen.queryByRole('region', { name: 'Avisos' })).not.toBeInTheDocument()
  })
})
