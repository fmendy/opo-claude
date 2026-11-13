import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as cliente from '@/api/cliente'
import { BuscadorPreguntas } from './BuscadorPreguntas'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

describe('BuscadorPreguntas', () => {
  afterEach(() => vi.restoreAllMocks())

  it('busca mientras se escribe y añade la pregunta elegida en la lista', async () => {
    const get = vi.spyOn(cliente.api, 'GET').mockResolvedValue(
      ok([
        { id: 12, enunciado: '¿Quién sanciona las leyes?', estado: 'ACTIVA' },
        { id: 15, enunciado: '¿Quién convoca las elecciones?', estado: 'BORRADOR' },
        { id: 20, enunciado: 'Ya añadida', estado: 'ACTIVA' },
      ]),
    )
    const anadir = vi.fn()
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <BuscadorPreguntas soloPublicas={false} excluir={[20]} anadir={anadir} />
      </QueryClientProvider>,
    )

    await userEvent.type(screen.getByRole('searchbox', { name: 'Buscar pregunta para añadir' }), 'quién')
    const lista = await screen.findByRole('listbox', { name: 'Preguntas encontradas' })
    expect(get).toHaveBeenLastCalledWith('/api/v1/preguntas/buscar', { params: { query: { texto: 'quién', soloPublicas: false } } })
    // Las que ya están en la plantilla no se ofrecen; los borradores propios se señalan
    expect(screen.queryByRole('option', { name: /Ya añadida/ })).not.toBeInTheDocument()
    expect(screen.getByRole('option', { name: '15. ¿Quién convoca las elecciones? (borrador)' })).toBeInTheDocument()

    // La primera coincidencia ya está elegida: se puede añadir sin tocar la lista
    expect(screen.getByRole('button', { name: 'Añadir la elegida' })).toBeEnabled()
    await userEvent.selectOptions(lista, '12')
    await userEvent.click(screen.getByRole('button', { name: 'Añadir la elegida' }))
    expect(anadir).toHaveBeenCalledWith({ id: 12, enunciado: '¿Quién sanciona las leyes?' })
  })
})
