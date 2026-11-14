import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import * as cliente from '@/api/cliente'
import { PiePagina } from '@/componentes/PiePagina'
import { Contacto } from './Contacto'
import { CatalogoOposiciones, FichaOposicion } from './Oposiciones'

const ok = (data: unknown, status = 200) => ({ data, response: new Response(null, { status }) }) as never

function pintar(contenido: React.ReactNode, ruta = '/') {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[ruta]}>{contenido}</MemoryRouter>
    </QueryClientProvider>,
  )
}

const FICHA = {
  oposicion: { id: 3, titulo: 'Auxiliar Administrativo', nivel: 'C2', nivelNombre: 'Subgrupo C2', descripcion: 'Cuerpo General' },
  preguntas: 120,
  convocatorias: [
    {
      id: 8, titulo: 'Convocatoria 2025', fechaConvocatoria: '2025-12-20', plazasConvocadas: 1700, plazasDiscapacidad: 170,
      enlaceBoe: 'https://www.boe.es/x', promocionInterna: false,
      enlaces: [{ titulo: 'Bases', url: 'https://inap.es/bases', tipo: 'BASES', tipoNombre: 'Bases' }],
      datos: [{ tipo: 'REQUISITOS', tipoNombre: 'Requisitos', valor: 'Graduado en ESO' }],
    },
  ],
  temas: [{ id: 11, orden: 1, titulo: 'La Constitución', preguntas: 40 }],
  categorias: [{ id: 5, nombre: 'Derecho constitucional', preguntas: 40 }],
  examenes: [{ id: 2, titulo: 'Ejercicio único', convocatoriaTitulo: 'Convocatoria 2025', numPreguntas: 110, duracionMinutos: 90 }],
}

describe('Portal', () => {
  afterEach(() => vi.restoreAllMocks())

  it('el catálogo filtra por nivel', async () => {
    const get = vi.spyOn(cliente.api, 'GET').mockImplementation(async (ruta: string) => {
      if (ruta === '/api/v1/catalogos/{nombre}') return ok([{ codigo: 'C2', nombre: 'Subgrupo C2' }])
      if (ruta === '/api/v1/categorias') return ok([])
      return ok([{ id: 3, titulo: 'Auxiliar Administrativo', nivel: 'C2', nivelNombre: 'Subgrupo C2', preguntas: 120, convocatorias: 1, examenes: 1 }])
    })
    pintar(<CatalogoOposiciones />, '/oposiciones')
    expect(await screen.findByRole('link', { name: /Auxiliar Administrativo/ })).toHaveAttribute('href', '/oposiciones/3')
    await screen.findByRole('option', { name: 'Subgrupo C2' })
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Nivel (subgrupo)' }), 'C2')
    expect(get).toHaveBeenLastCalledWith('/api/v1/oposiciones/catalogo', {
      params: { query: { texto: undefined, nivel: 'C2', categoriaId: undefined } },
    })
  })

  it('la ficha muestra convocatorias, exámenes, temario y categorías', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(ok(FICHA))
    pintar(
      <Routes>
        <Route path="/oposiciones/:id" element={<FichaOposicion />} />
      </Routes>,
      '/oposiciones/3',
    )
    expect(await screen.findByRole('heading', { name: 'Auxiliar Administrativo' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Practicar (120 preguntas)' })).toHaveAttribute('href', '/practicar?oposicionId=3')
    const edicion = screen.getByRole('heading', { name: 'Convocatoria 2025', level: 3 }).closest('div')!.parentElement!
    expect(within(edicion).getByText(/1700 \(170 reservadas/)).toBeInTheDocument()
    expect(within(edicion).getByText('Graduado en ESO')).toBeInTheDocument()
    expect(within(edicion).getByRole('link', { name: /Bases/ })).toHaveAttribute('href', 'https://inap.es/bases')
    expect(screen.getByRole('link', { name: /Ejercicio único/ })).toHaveAttribute('href', '/examenes/oficiales/2')
    expect(screen.getByRole('link', { name: '40 preguntas' })).toHaveAttribute('href', '/practicar?oposicionId=3&temaId=11')
    expect(screen.getByRole('link', { name: /Derecho constitucional/ })).toHaveAttribute('href', '/practicar?oposicionId=3&categoriaId=5')
  })

  it('el pie muestra los enlaces de interés y la versión', async () => {
    vi.spyOn(cliente.api, 'GET').mockResolvedValue(
      ok([{ id: 1, nombre: 'Boletines y normativa', enlaces: [{ id: 1, titulo: 'Boletín Oficial del Estado', url: 'https://www.boe.es/' }] }]),
    )
    pintar(<PiePagina />)
    expect(await screen.findByRole('link', { name: 'Boletín Oficial del Estado' })).toHaveAttribute('href', 'https://www.boe.es/')
    expect(screen.getByRole('link', { name: 'Contacta con nosotros' })).toHaveAttribute('href', '/contacto')
    expect(screen.getByText(`Versión ${__VERSION_APP__}`)).toBeInTheDocument()
  })

  it('sin sesión, el contacto pide un email', async () => {
    const post = vi.spyOn(cliente.api, 'POST').mockResolvedValue(ok({ id: 7 }, 201))
    pintar(<Contacto />, '/contacto')
    expect(screen.getByRole('textbox', { name: 'Email' })).toBeRequired()
    await userEvent.type(screen.getByRole('textbox', { name: 'Email' }), 'ana@ejemplo.es')
    await userEvent.type(screen.getByRole('textbox', { name: 'Asunto' }), 'Duda')
    await userEvent.type(screen.getByRole('textbox', { name: 'Mensaje' }), '¿Tenéis exámenes de 2024?')
    await userEvent.click(screen.getByRole('button', { name: 'Enviar' }))
    expect(post).toHaveBeenCalledWith('/api/v1/contacto', {
      body: { nombre: undefined, email: 'ana@ejemplo.es', asunto: 'Duda', mensaje: '¿Tenéis exámenes de 2024?' },
    })
    expect(await screen.findByText(/n\.º 7/)).toBeInTheDocument()
  })
})
