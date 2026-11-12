import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as cliente from '@/api/cliente'
import { Importar } from './Importar'

const vista = {
  lote: { id: 5, nombreFichero: 'preguntas.csv', estado: 'VALIDADA', filasTotales: 3, filasCorrectas: 1, filasErroneas: 2, filasImportadas: 0 },
  incidencias: [
    { fila: 2, columna: 'correcta', mensaje: 'La correcta debe ser un número entre 1 y 3.', bloqueante: true },
    { fila: 4, columna: 'enunciado', mensaje: 'Se parece a la pregunta 9.', bloqueante: false, preguntaRelacionadaId: 9 },
  ],
  incidenciasOmitidas: 0,
}

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <Importar />
    </QueryClientProvider>,
  )
}

describe('Importar', () => {
  beforeEach(() => {
    vi.spyOn(cliente.api, 'GET').mockImplementation((async (ruta: string) => ({
      data: ruta === '/api/v1/importaciones' ? [] : vista,
      response: new Response(null, { status: 200 }),
    })) as never)
  })
  afterEach(() => vi.restoreAllMocks())

  it('sube el fichero y muestra la vista previa con errores y avisos', async () => {
    const subir = vi.spyOn(cliente, 'subirFichero').mockResolvedValue(vista)
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue({
      data: { ...vista, lote: { ...vista.lote, estado: 'IMPORTANDO' } },
      response: new Response(null, { status: 202 }),
    } as never)
    pintar()

    const fichero = new File(['enunciado;opcion_1\n'], 'preguntas.csv', { type: 'text/csv' })
    await userEvent.upload(screen.getByLabelText('Subir fichero CSV', { selector: 'input' }), fichero)
    expect(subir).toHaveBeenCalledWith('/api/v1/importaciones', 'fichero', fichero)

    const tabla = await screen.findByRole('table')
    const filas = within(tabla).getAllByRole('row')
    expect(filas).toHaveLength(3)
    expect(filas[1]).toHaveTextContent('correcta')
    expect(within(filas[1]!).getByLabelText('Error')).toBeInTheDocument()
    expect(within(filas[2]!).getByLabelText('Aviso')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Descargar filas rechazadas/ })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Importar 1 pregunta' }))
    expect(post).toHaveBeenCalledWith('/api/v1/importaciones/{id}/confirmar', { params: { path: { id: 5 } } })
    expect(await screen.findByText(/Importando en segundo plano \(1 filas válidas\)/)).toBeInTheDocument()
  })
})
