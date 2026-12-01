import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { Consentimiento } from '@/componentes/Consentimiento'
import { Cuenta } from './Cuenta'

const ok = (data: unknown, status = 200) => ({ data, response: new Response(null, { status }) }) as never

function pintar(contenido: React.ReactNode) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>{contenido}</MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Cuenta y RGPD', () => {
  beforeEach(() => useSesion.setState({ usuario: { id: 7, nick: 'ana', roles: ['OPOSITOR'] }, tokenAcceso: 'x', tokenRefresco: 'y' }))
  afterEach(() => vi.restoreAllMocks())

  it('borra la cuenta solo tras escribir el nick y cierra la sesión', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok({ id: 7, nick: 'ana', roles: ['OPOSITOR'], telegram: false }))
    const borrar = vi.spyOn(cliente.api, 'DELETE').mockResolvedValue(ok(undefined, 204))
    pintar(<Cuenta />)

    await userEvent.click(await screen.findByRole('button', { name: 'Quiero borrar mi cuenta' }))
    const definitivo = screen.getByRole('button', { name: 'Borrar definitivamente' })
    expect(definitivo).toBeDisabled()
    await userEvent.type(screen.getByRole('textbox', { name: 'Escribe tu nick (ana) para confirmar' }), 'ana')
    await userEvent.click(definitivo)
    expect(borrar).toHaveBeenCalledWith('/api/v1/cuenta', { body: { confirmacion: 'ana' } })
    await vi.waitFor(() => expect(useSesion.getState().usuario).toBeNull())
  })

  it('activa la pregunta del día con la zona del navegador y cambia su hora', async () => {
    const prefs = { plazos: false, planSemanal: false, preguntaDiaria: false, horaPregunta: '09:00', zona: 'Europe/Madrid', resumenSemanal: false, telegram: true }
    vi.spyOn(cliente.api, 'GET').mockImplementation(((ruta: string) =>
      Promise.resolve(ruta === '/api/v1/preferencias-avisos' ? ok(prefs) : ok({ id: 7, nick: 'ana', roles: ['OPOSITOR'] }))) as never)
    const fijar = vi
      .spyOn(cliente.api, 'PUT')
      .mockResolvedValueOnce(ok({ ...prefs, preguntaDiaria: true }))
      .mockResolvedValueOnce(ok({ ...prefs, preguntaDiaria: true, horaPregunta: '07:30' }))
    pintar(<Cuenta />)

    await userEvent.click(await screen.findByRole('checkbox', { name: /una pregunta para responder en el bot/ }))
    expect(fijar).toHaveBeenLastCalledWith('/api/v1/preferencias-avisos', {
      body: expect.objectContaining({ preguntaDiaria: true, zona: Intl.DateTimeFormat().resolvedOptions().timeZone }),
    })
    const hora = await screen.findByLabelText('a partir de las')
    await userEvent.clear(hora)
    await userEvent.type(hora, '07:30')
    await userEvent.tab()
    expect(fijar).toHaveBeenLastCalledWith('/api/v1/preferencias-avisos', { body: expect.objectContaining({ horaPregunta: '07:30' }) })
    expect(screen.getByRole('checkbox', { name: /resumen de tu semana/ })).not.toBeChecked()
  })

  it('pide aceptar la política vigente', async () => {
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok(undefined, 204))
    pintar(<Consentimiento version="2026-11-13" />)

    const aceptar = screen.getByRole('button', { name: 'Aceptar y continuar' })
    expect(aceptar).toBeDisabled()
    await userEvent.click(screen.getByRole('checkbox', { name: /He leído y acepto/ }))
    await userEvent.click(aceptar)
    expect(post).toHaveBeenCalledWith('/api/v1/cuenta/consentimiento', { body: { version: '2026-11-13' } })
    expect(screen.getByRole('link', { name: 'Política de privacidad' })).toHaveAttribute('href', '/privacidad')
  })
})
