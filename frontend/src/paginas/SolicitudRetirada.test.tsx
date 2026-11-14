import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { AdminRetiradas } from './admin/Retiradas'
import { SolicitudRetirada } from './SolicitudRetirada'

const ok = (data: unknown, status = 200) => ({ data, response: new Response(null, { status }) }) as never

function pintar(contenido: React.ReactNode, ruta = '/') {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[ruta]}>{contenido}</MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Derechos de autor', () => {
  afterEach(() => vi.restoreAllMocks())

  it('envía la solicitud pública con la pregunta del enlace', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok({ id: 42, enunciado: '¿Quién sanciona las leyes?' }))
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok({ id: 9 }, 201))
    pintar(<SolicitudRetirada />, '/retirada?pregunta=42')

    // Se ve el enunciado de la pregunta, ni su número ni un campo para cambiarla
    expect(await screen.findByText('¿Quién sanciona las leyes?')).toBeInTheDocument()
    expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument()
    await userEvent.type(screen.getByRole('textbox', { name: 'Tu nombre o el de la entidad' }), 'Editorial Sol')
    await userEvent.type(screen.getByRole('textbox', { name: 'Email de contacto' }), 'legal@sol.es')
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Tu relación con la obra' }), 'REPRESENTANTE')
    await userEvent.type(screen.getByRole('textbox', { name: 'Obra protegida' }), 'Manual de Derecho')
    await userEvent.type(screen.getByRole('textbox', { name: 'Qué parte reproduce la pregunta' }), 'El ejercicio 12 del capítulo 4.')
    const enviar = screen.getByRole('button', { name: 'Enviar solicitud' })
    expect(enviar).toBeDisabled()
    await userEvent.click(screen.getByRole('checkbox', { name: /Declaro de buena fe/ }))
    await userEvent.click(enviar)

    expect(post).toHaveBeenCalledWith('/api/v1/solicitudes-retirada', {
      body: {
        preguntaId: 42,
        nombre: 'Editorial Sol',
        email: 'legal@sol.es',
        relacion: 'REPRESENTANTE',
        obra: 'Manual de Derecho',
        descripcion: 'El ejercicio 12 del capítulo 4.',
        declaracion: true,
      },
    })
    expect(await screen.findByText(/Hemos recibido la solicitud nº 9/)).toBeInTheDocument()
  })

  it('sin pregunta explica cómo llegar desde la práctica', () => {
    pintar(<SolicitudRetirada />, '/retirada')
    expect(screen.getByText(/ábrela al practicar/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Enviar solicitud' })).not.toBeInTheDocument()
  })

  it('el administrador acepta una solicitud y retira la pregunta', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(
      ok({
        contenido: [
          {
            id: 5, preguntaId: 42, enunciado: '¿Pregunta copiada?', estadoPregunta: 'ACTIVA', nombre: 'Editorial Sol',
            email: 'legal@sol.es', relacion: 'TITULAR', obra: 'Manual', descripcion: 'Capítulo 4', estado: 'PENDIENTE',
          },
        ],
        totalPaginas: 1,
      }),
    )
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok({ id: 5, estado: 'ACEPTADA' }))
    pintar(<AdminRetiradas />)

    expect(await screen.findByText('¿Pregunta copiada?')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'legal@sol.es' })).toHaveAttribute('href', 'mailto:legal@sol.es')
    await userEvent.click(screen.getByRole('button', { name: 'Aceptar y retirar la pregunta' }))
    expect(post).toHaveBeenCalledWith('/api/v1/admin/solicitudes-retirada/{id}/resolver', {
      params: { path: { id: 5 } },
      body: { aceptar: true, nota: undefined },
    })
  })
})
