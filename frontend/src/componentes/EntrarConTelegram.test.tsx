import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { api } from '@/api/cliente'
import { EntrarConTelegram } from './EntrarConTelegram'

vi.mock('qrcode', () => ({ default: { toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,AAAA') } }))

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

function pintar(alEntrar = vi.fn()) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={qc}>
      <EntrarConTelegram alEntrar={alEntrar} />
    </QueryClientProvider>,
  )
  return alEntrar
}

describe('EntrarConTelegram', () => {
  afterEach(() => vi.restoreAllMocks())

  it('muestra el enlace al bot y entra cuando el usuario confirma en Telegram', async () => {
    const estados = ['PENDIENTE', 'ESPERANDO_CONFIRMACION', 'CONFIRMADA']
    vi.spyOn(api, 'POST').mockImplementation((async (ruta: string) => {
      if (ruta === '/api/v1/auth/telegram/iniciar') {
        return ok({ token: 'tok', enlace: 'https://t.me/oposiciones_web_bot?start=tok', bot: 'oposiciones_web_bot' })
      }
      const estado = estados.shift() ?? 'CONFIRMADA'
      return ok({ estado, sesion: estado === 'CONFIRMADA' ? { tokenAcceso: 'jwt', tokenRefresco: 'ref' } : undefined })
    }) as never)
    const alEntrar = pintar()

    await userEvent.click(screen.getByRole('button', { name: /Entrar con Telegram/ }))
    const enlace = await screen.findByRole('link', { name: /Abrir @oposiciones_web_bot/ })
    expect(enlace).toHaveAttribute('href', 'https://t.me/oposiciones_web_bot?start=tok')
    expect(enlace).toHaveAttribute('rel', 'noopener noreferrer')
    expect(await screen.findByAltText(/Código QR/)).toBeInTheDocument()
    expect(await screen.findByText(/pulsa «Sí, soy yo» en Telegram/, {}, { timeout: 4000 })).toBeInTheDocument()
    await vi.waitFor(() => expect(alEntrar).toHaveBeenCalledWith('jwt', 'ref'), { timeout: 5000 })
  }, 10_000)

  it('explica cuando Telegram no está disponible', async () => {
    vi.spyOn(api, 'POST').mockResolvedValue({
      error: { codigo: 'telegram-no-disponible', detail: 'x' },
      response: new Response(null, { status: 503 }),
    } as never)
    pintar()
    await userEvent.click(screen.getByRole('button', { name: /Entrar con Telegram/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('no está disponible')
  })
})
