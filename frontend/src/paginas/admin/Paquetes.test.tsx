import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import * as cliente from '@/api/cliente'
import { AdminPaquetes } from './Paquetes'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never

const resumen = {
  normasNuevas: 0, oposicionesNuevas: 0, temasNuevos: 0, categoriasNuevas: 0, preguntasNuevas: 1, preguntasModificadas: 1,
  preguntasAdoptadas: 0, preguntasSinCambios: 750, preguntasOmitidas: 0, examenesNuevos: 0, plantillasNuevas: 0, errores: 1, avisos: 0,
}

const detalle = (estado: string) => ({
  paquete: { id: 4, nombre: 'hacienda.json', estado, fechaCreacion: '2026-11-14T10:00:00Z', creadoPor: 'demo-admin', resumen },
  diferencias: {
    resumen,
    normasNuevas: [], oposicionesNuevas: [], categoriasNuevas: [], examenesNuevos: [], plantillasNuevas: [], avisos: [],
    errores: [{ elemento: 'Pregunta CTH-mal-001', mensaje: 'La categoría «X» no está en la lista de categorías del paquete.' }],
    preguntas: [
      {
        clave: 'CTH-civil-01-001', accion: 'MODIFICADA', preguntaId: 9, enunciado: 'Según el Código Civil, la personalidad se adquiere:',
        campos: [{ campo: 'Explicación', antes: 'Texto viejo', despues: 'Texto nuevo' }],
      },
      { clave: 'CTH-irpf-02-001', accion: 'NUEVA', enunciado: '¿Qué grava el IRPF?', campos: [] },
    ],
  },
})

function pintar() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <AdminPaquetes />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('AdminPaquetes', () => {
  afterEach(() => vi.restoreAllMocks())

  it('analiza un paquete, enseña sus cambios campo a campo y lo aplica tras confirmar', async () => {
    vi.spyOn(cliente.api, 'GET').mockImplementation((async (ruta: string) =>
      ruta === '/api/v1/oposiciones' ? ok({ contenido: [{ id: 6, titulo: 'Cuerpo Técnico de Hacienda' }] })
      : ruta === '/api/v1/admin/paquetes' ? ok([])
      : ok(detalle('ANALIZADO'))) as never)
    const subir = vi.spyOn(cliente, 'subirFichero').mockResolvedValue(detalle('ANALIZADO'))
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok(detalle('APLICANDO')))
    pintar()

    expect(await screen.findByText('Todavía no se ha subido ningún paquete.')).toBeInTheDocument()
    expect(await screen.findByRole('option', { name: 'Cuerpo Técnico de Hacienda' })).toBeInTheDocument()

    const fichero = new File(['{}'], 'hacienda.json', { type: 'application/json' })
    await userEvent.upload(screen.getByLabelText('Elegir paquete (.json)'), fichero)
    expect(subir).toHaveBeenCalledWith('/api/v1/admin/paquetes', 'fichero', fichero)

    const resumenCambios = await screen.findByRole('list', { name: 'Resumen de cambios' })
    expect(within(resumenCambios).getByText('1 pregunta nueva')).toBeInTheDocument()
    expect(within(resumenCambios).getByText('1 pregunta modificada')).toBeInTheDocument()
    expect(within(resumenCambios).getByText('750 preguntas sin cambios')).toBeInTheDocument()
    expect(screen.getByText(/La categoría «X» no está/)).toBeInTheDocument()

    const tabla = screen.getByRole('table', { name: 'Cambios de la pregunta CTH-civil-01-001' })
    const fila = within(tabla).getByRole('row', { name: /Explicación/ })
    expect(within(fila).getByText('Texto viejo')).toBeInTheDocument()
    expect(within(fila).getByText('Texto nuevo')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Aplicar paquete' }))
    expect(post).not.toHaveBeenCalled()
    await userEvent.click(screen.getByRole('button', { name: 'Sí, aplicar el paquete' }))
    expect(post).toHaveBeenCalledWith('/api/v1/admin/paquetes/{id}/aplicar', { params: { path: { id: 4 } } })
    expect(await screen.findByText('Aplicando el paquete… Esta pantalla se actualiza sola.')).toBeInTheDocument()
  })
})
