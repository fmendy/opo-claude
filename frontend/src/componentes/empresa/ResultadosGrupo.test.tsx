import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as cliente from '@/api/cliente'
import { ResultadosGrupo } from './ResultadosGrupo'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never
const cifras = (respuestas: number, aciertos: number) => ({
  respuestas,
  aciertos,
  fallos: respuestas - aciertos,
  blancos: 0,
  porcentajeAcierto: respuestas ? (100 * aciertos) / respuestas : null,
})

describe('ResultadosGrupo', () => {
  afterEach(() => vi.restoreAllMocks())

  it('muestra el total, cada alumno y el detalle por categoría al pulsar su nick', async () => {
    vi.spyOn(cliente.api, 'GET').mockImplementation(((ruta: string) =>
      Promise.resolve(
        ruta === '/api/v1/grupos/{id}/estadisticas'
          ? ok({
              grupoId: 4,
              cifras: cifras(3, 2),
              alumnos: [
                { usuarioId: 9, nick: 'ana', cifras: cifras(2, 1), ultimaRespuesta: '2026-11-10T10:00:00Z' },
                { usuarioId: 10, nick: 'luis', cifras: cifras(0, 0) },
              ],
              porCategoria: [{ id: 1, nombre: 'Leyes', cifras: cifras(3, 2) }],
            })
          : ok({ usuarioId: 9, nick: 'ana', cifras: cifras(2, 1), porCategoria: [{ id: 1, nombre: 'Leyes', cifras: cifras(2, 1) }] }),
      )) as never)
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ResultadosGrupo grupoId={4} />
      </QueryClientProvider>,
    )

    const alumnos = await screen.findByRole('table', { name: 'Resultados por alumno' })
    const filas = within(alumnos).getAllByRole('row')
    expect(filas[1]).toHaveTextContent('ana')
    expect(filas[1]).toHaveTextContent('50 %')
    expect(filas[2]).toHaveTextContent('—')
    expect(screen.getByRole('table', { name: 'Por categoría' })).toHaveTextContent('Leyes')

    await userEvent.click(screen.getByRole('button', { name: 'ana' }))
    expect(await screen.findByRole('table', { name: 'Categorías de ana' })).toHaveTextContent('50 %')
  })
})
