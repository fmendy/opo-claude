import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { MiEmpresa } from './Empresa'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <MiEmpresa />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('MiEmpresa', () => {
  beforeEach(() => useSesion.setState({ usuario: { id: 7, nick: 'ana', roles: ['OPOSITOR'] }, tokenAcceso: null, tokenRefresco: null }))
  afterEach(() => vi.restoreAllMocks())

  it('sin empresas muestra el formulario de alta y envía la solicitud', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok([]))
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok({ id: 1 }))
    pintar()

    expect(await screen.findByRole('heading', { name: 'Registrar mi empresa' })).toBeInTheDocument()
    await userEvent.type(screen.getByRole('textbox', { name: 'Nombre comercial' }), 'Academia Sol')
    await userEvent.type(screen.getByRole('textbox', { name: 'NIF o CIF' }), 'B12345674')
    await userEvent.click(screen.getByRole('button', { name: 'Enviar solicitud' }))
    expect(post).toHaveBeenCalledWith('/api/v1/empresas', {
      body: { nombre: 'Academia Sol', identificadorFiscal: 'B12345674', descripcion: undefined, version: undefined },
    })
  })

  it('muestra el motivo del rechazo y deja añadir gestores en una verificada', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(
      ok([
        {
          id: 1, nombre: 'Academia Luna', identificadorFiscal: 'B12345674', estado: 'RECHAZADA', motivoEstado: 'Falta la web',
          miRol: 'PROPIETARIO', miembros: [{ usuarioId: 7, nick: 'ana', rol: 'PROPIETARIO' }], version: 2,
        },
        {
          id: 2, nombre: 'Academia Sol', identificadorFiscal: '12345678Z', estado: 'VERIFICADA', miRol: 'PROPIETARIO',
          miembros: [{ usuarioId: 7, nick: 'ana', rol: 'PROPIETARIO' }, { usuarioId: 9, nick: 'luis', rol: 'GESTOR' }], version: 1,
        },
      ]),
    )
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok({ id: 2 }))
    pintar()

    expect(await screen.findByText('Falta la web')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Corregir y reenviar' })).toBeInTheDocument()
    expect(screen.getByText('Verificada')).toBeInTheDocument()
    // Solo la verificada permite añadir gestores
    expect(screen.getAllByRole('textbox', { name: 'Nick del nuevo gestor' })).toHaveLength(1)
    await userEvent.type(screen.getByRole('textbox', { name: 'Nick del nuevo gestor' }), 'marta')
    await userEvent.click(screen.getByRole('button', { name: 'Añadir gestor' }))
    expect(post).toHaveBeenCalledWith('/api/v1/empresas/{id}/gestores', { params: { path: { id: 2 } }, body: { nick: 'marta' } })
  })
})
