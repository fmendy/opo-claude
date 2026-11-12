import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { api } from '@/api/cliente'
import { FormularioReporte } from './FormularioReporte'

const respuesta = (status: number, cuerpo: unknown) => ({
  data: status < 400 ? cuerpo : undefined,
  error: status >= 400 ? cuerpo : undefined,
  response: new Response(null, { status }),
})

function pintar() {
  const cliente = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={cliente}>
      <FormularioReporte preguntaId={7} versionId={70} />
    </QueryClientProvider>,
  )
}

describe('FormularioReporte', () => {
  beforeEach(() => {
    vi.spyOn(api, 'GET').mockResolvedValue(
      respuesta(200, [
        { codigo: 'RESPUESTA_INCORRECTA', nombre: 'Respuesta incorrecta' },
        { codigo: 'OTRO', nombre: 'Otro' },
      ]) as never,
    )
  })
  afterEach(() => vi.restoreAllMocks())

  it('envía motivo, comentario y la versión mostrada', async () => {
    const post = vi.spyOn(api, 'POST').mockResolvedValue(respuesta(201, { id: 1 }) as never)
    pintar()
    await userEvent.click(screen.getByRole('button', { name: /Reportar un problema/ }))
    const enviar = screen.getByRole('button', { name: 'Enviar reporte' })
    expect(enviar).toBeDisabled()

    await userEvent.selectOptions(await screen.findByLabelText('Motivo'), 'RESPUESTA_INCORRECTA')
    await userEvent.type(screen.getByLabelText(/Comentario/), 'La correcta es la B')
    await userEvent.click(enviar)

    expect(await screen.findByRole('status')).toHaveTextContent('Gracias')
    expect(post).toHaveBeenCalledWith('/api/v1/preguntas/{id}/reportes', {
      params: { path: { id: 7 } },
      body: { motivo: 'RESPUESTA_INCORRECTA', comentario: 'La correcta es la B', versionId: 70 },
    })
  })

  it('con el motivo «Otro» exige comentario y avisa si ya se había reportado', async () => {
    vi.spyOn(api, 'POST').mockResolvedValue(
      respuesta(409, { codigo: 'reporte-duplicado', detail: 'Ya has reportado esta pregunta.' }) as never,
    )
    pintar()
    await userEvent.click(screen.getByRole('button', { name: /Reportar un problema/ }))
    await userEvent.selectOptions(await screen.findByLabelText('Motivo'), 'OTRO')
    expect(screen.getByLabelText('Explica el problema')).toBeRequired()
    await userEvent.type(screen.getByLabelText('Explica el problema'), 'Falta un dato')
    await userEvent.click(screen.getByRole('button', { name: 'Enviar reporte' }))
    expect(await screen.findByRole('status')).toHaveTextContent('Ya habías reportado esta pregunta.')
  })
})
