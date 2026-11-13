import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { api } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import i18n from '@/i18n'
import { EditorPregunta } from './EditorPregunta'
import { aPeticion, desdeDetalle, formularioVacio, problemas } from './formularioPregunta'

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) }) as never
const t = i18n.t.bind(i18n)

describe('formulario de pregunta', () => {
  it('detecta los problemas antes de enviar', () => {
    const f = formularioVacio()
    expect(problemas(f, t)).toEqual(
      expect.arrayContaining([expect.stringContaining('10 caracteres'), expect.stringContaining('entre 2 y 6')]),
    )
    f.enunciado = '¿Cuál es la capital de España?'
    f.opciones = [
      { texto: 'Madrid', correcta: true, posicionFija: false },
      { texto: 'Toledo', correcta: false, posicionFija: false },
    ]
    expect(problemas(f, t)).toEqual([])
    f.opciones[1]!.correcta = true
    expect(problemas(f, t)).toEqual([expect.stringContaining('exactamente una')])
  })

  it('convierte el detalle de la API en formulario y de vuelta en petición', () => {
    const f = desdeDetalle({
      id: 5,
      tipo: 'TEST',
      enunciado: 'Enunciado de prueba',
      opciones: [
        { id: 1, texto: 'Sí', correcta: true, posicionFija: false },
        { id: 2, texto: 'Ninguna de las anteriores', correcta: false, posicionFija: true },
      ],
      temas: [{ id: 9, titulo: 'La Constitución', oposicionTitulo: 'Auxiliar' }],
      categorias: [{ id: 3, nombre: 'Constitucional' }],
      fundamentos: [{ normaId: 1, normaTitulo: 'CE', articulo: 'art. 1', url: 'https://www.boe.es/x#a1' }],
      origen: 'OFICIAL',
      version: 4,
    })
    const p = aPeticion(f, 4)
    expect(p).toMatchObject({
      enunciado: 'Enunciado de prueba',
      temaIds: [9],
      categoriaIds: [3],
      origen: 'OFICIAL',
      version: 4,
      fundamentos: [{ normaId: 1, articulo: 'art. 1', url: 'https://www.boe.es/x#a1' }],
    })
    expect(p.opciones![1]).toEqual({ texto: 'Ninguna de las anteriores', correcta: false, posicionFija: true })
    // Al modificar no se envía «publicar»
    expect(p.publicar).toBeUndefined()
  })
})

describe('EditorPregunta', () => {
  afterEach(() => vi.restoreAllMocks())

  it('crea una pregunta test y lleva a su ficha', async () => {
    vi.spyOn(api, 'GET').mockImplementation((async (ruta: string) => {
      if (ruta === '/api/v1/categorias') return ok([{ id: 3, nombre: 'Constitucional' }])
      if (ruta === '/api/v1/oposiciones') return ok({ contenido: [] })
      if (ruta === '/api/v1/catalogos/{nombre}') return ok([{ codigo: 'PROPIA', nombre: 'Propia' }])
      if (ruta === '/api/v1/preguntas/{id}') return ok({ id: 77, tipo: 'TEST', estado: 'BORRADOR', enunciado: 'x', version: 1 })
      return ok([])
    }) as never)
    const post = vi.spyOn(api, 'POST').mockResolvedValue(ok({ id: 77, estado: 'BORRADOR', version: 1 }))
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const router = createMemoryRouter(
      [
        { path: '/mis-preguntas/:id', element: <EditorPregunta /> },
        { path: '/mis-preguntas', element: <p>lista</p> },
      ],
      { initialEntries: ['/mis-preguntas/nueva'] },
    )
    render(
      <QueryClientProvider client={qc}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    )

    await userEvent.type(await screen.findByLabelText('Enunciado'), '¿Cuál es la capital de España?')
    await userEvent.type(screen.getByLabelText('Texto de la opción 1'), 'Madrid')
    await userEvent.type(screen.getByLabelText('Texto de la opción 2'), 'Toledo')
    await userEvent.click(screen.getByLabelText('Quitar la opción 4'))
    await userEvent.click(screen.getByLabelText('Quitar la opción 3'))
    await userEvent.click(screen.getByLabelText('Marcar la opción 2 como correcta'))
    await userEvent.click(await screen.findByRole('button', { name: 'Constitucional' }))
    await userEvent.click(screen.getByRole('button', { name: /Crear pregunta/ }))

    expect(post).toHaveBeenCalledWith('/api/v1/preguntas', {
      body: expect.objectContaining({
        tipo: 'TEST',
        enunciado: '¿Cuál es la capital de España?',
        categoriaIds: [3],
        publicar: false,
        opciones: [
          { texto: 'Madrid', correcta: false, posicionFija: false },
          { texto: 'Toledo', correcta: true, posicionFija: false },
        ],
      }),
    })
    await vi.waitFor(() => expect(router.state.location.pathname).toBe('/mis-preguntas/77'))
  })

  it('crea una pregunta de empresa con sus categorías propias', async () => {
    useSesion.setState({ usuario: { id: 1, nick: 'ana', roles: ['OPOSITOR', 'EMPRESA'] } })
    vi.spyOn(api, 'GET').mockImplementation((async (ruta: string) => {
      if (ruta === '/api/v1/categorias')
        return ok([
          { id: 3, nombre: 'Constitucional' },
          { id: 8, nombre: 'Simulacros Sol', empresaId: 2 },
          { id: 9, nombre: 'De otra academia', empresaId: 5 },
        ])
      if (ruta === '/api/v1/empresas/mias') return ok([{ id: 2, nombre: 'Academia Sol', estado: 'VERIFICADA', miRol: 'GESTOR' }])
      if (ruta === '/api/v1/oposiciones') return ok({ contenido: [] })
      return ok([])
    }) as never)
    const post = vi.spyOn(api, 'POST').mockResolvedValue(ok({ id: 78, estado: 'BORRADOR', version: 1 }))
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const router = createMemoryRouter([{ path: '/mis-preguntas/:id', element: <EditorPregunta /> }], {
      initialEntries: ['/mis-preguntas/nueva?empresa=2'],
    })
    render(
      <QueryClientProvider client={qc}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    )

    const destino = await screen.findByRole('combobox', { name: '¿Quién verá esta pregunta?' })
    expect(destino).toHaveValue('2:EMPRESA')
    await userEvent.click(await screen.findByRole('button', { name: 'Simulacros Sol' }))
    // Al pasar a pública se quitan las categorías de la empresa
    await userEvent.selectOptions(destino, '')
    expect(screen.queryByRole('button', { name: 'Simulacros Sol' })).not.toBeInTheDocument()
    await userEvent.selectOptions(destino, '2:EMPRESA')
    expect(screen.getByRole('button', { name: 'Simulacros Sol' })).toHaveAttribute('aria-pressed', 'false')
    await userEvent.click(screen.getByRole('button', { name: 'Simulacros Sol' }))
    // Las categorías de otra empresa no se ofrecen
    expect(screen.queryByRole('button', { name: 'De otra academia' })).not.toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Enunciado'), '¿Cuántos artículos tiene la Constitución?')
    await userEvent.type(screen.getByLabelText('Texto de la opción 1'), '169')
    await userEvent.type(screen.getByLabelText('Texto de la opción 2'), '170')
    await userEvent.click(screen.getByLabelText('Quitar la opción 4'))
    await userEvent.click(screen.getByLabelText('Quitar la opción 3'))
    await userEvent.click(screen.getByRole('button', { name: /Crear pregunta/ }))
    expect(post).toHaveBeenCalledWith('/api/v1/preguntas', { body: expect.objectContaining({ empresaId: 2, visibilidad: 'EMPRESA', categoriaIds: [8] }) })
  })

  it('no envía nada si faltan datos y explica qué falta', async () => {
    vi.spyOn(api, 'GET').mockResolvedValue(ok([]))
    const post = vi.spyOn(api, 'POST')
    const qc = new QueryClient()
    const router = createMemoryRouter([{ path: '/mis-preguntas/:id', element: <EditorPregunta /> }], {
      initialEntries: ['/mis-preguntas/nueva'],
    })
    render(
      <QueryClientProvider client={qc}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    )
    await userEvent.click(await screen.findByRole('button', { name: /Crear pregunta/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('al menos 10 caracteres')
    expect(post).not.toHaveBeenCalled()
  })
})
