import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { Progreso } from './Progreso'

const semana = ['2026-11-07', '2026-11-08', '2026-11-09', '2026-11-10', '2026-11-11', '2026-11-12', '2026-11-13'].map((fecha, i) => ({
  fecha,
  respuestas: i >= 4 ? 25 : 0,
  objetivoCumplido: i >= 4 && i < 6,
}))

const progreso = {
  preferencias: { activa: true, objetivoDiario: 20 },
  zona: 'Europe/Madrid',
  hoy: 5,
  racha: 3,
  rachaEnRiesgo: false,
  mejorRacha: 8,
  semana: semana.map((d, i) => (i === 6 ? { ...d, respuestas: 5, objetivoCumplido: false } : d)),
  medallas: [
    { codigo: 'RACHA_3', umbral: 3, valor: 3, fecha: '2026-11-13T10:00:00Z', nueva: true },
    { codigo: 'RACHA_7', umbral: 7, valor: 3, nueva: false },
  ],
  oposiciones: [{ oposicionId: 1, titulo: 'Auxiliar Administrativo', acertadas: 50, total: 200, porcentaje: 25 }],
}

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <Progreso />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Progreso', () => {
  afterEach(() => vi.restoreAllMocks())

  it('muestra racha, objetivo, medallas y progreso por oposición', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue({ data: progreso, response: new Response(null, { status: 200 }) } as never)
    pintar()

    expect(await screen.findByText('3 días de racha')).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('¡Nueva medalla: Constancia!')
    expect(screen.getByRole('progressbar', { name: 'Objetivo de hoy' })).toHaveAttribute('aria-valuenow', '5')
    expect(screen.getByText('5 de 20 preguntas')).toBeInTheDocument()
    const dias = within(screen.getByRole('list', { name: 'Últimos 7 días' })).getAllByRole('listitem')
    expect(dias).toHaveLength(7)
    expect(dias[5]).toHaveTextContent('objetivo cumplido, 25 respuestas')

    expect(screen.getByText('1 de 2 conseguidas')).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Avance hacia Una semana' })).toHaveAttribute('aria-valuenow', '3')
    expect(screen.getByRole('progressbar', { name: 'Preguntas acertadas en Auxiliar Administrativo' })).toHaveAttribute('aria-valuemax', '200')
  })

  it('desactivada solo muestra las preferencias y permite reactivarla', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue({
      data: { preferencias: { activa: false, objetivoDiario: 30 }, zona: 'UTC', semana: [], medallas: [], oposiciones: [] },
      response: new Response(null, { status: 200 }),
    } as never)
    const put = vi.spyOn(cliente.api, 'PUT').mockResolvedValue({
      data: { activa: true, objetivoDiario: 30 },
      response: new Response(null, { status: 200 }),
    } as never)
    pintar()

    expect(await screen.findByText(/Tienes la racha y las medallas desactivadas/)).toBeInTheDocument()
    expect(screen.queryByText('Medallas')).not.toBeInTheDocument()
    const casilla = screen.getByRole('checkbox', { name: 'Mostrar racha, objetivo diario y medallas' })
    expect(casilla).not.toBeChecked()
    expect(screen.getByRole('spinbutton', { name: 'Objetivo diario (preguntas)' })).toHaveValue(30)
    await userEvent.click(casilla)
    await userEvent.click(screen.getByRole('button', { name: 'Guardar' }))
    expect(put).toHaveBeenCalledWith('/api/v1/progreso/preferencias', { body: { activa: true, objetivoDiario: 30 } })
  })
})
