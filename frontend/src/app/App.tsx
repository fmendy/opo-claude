import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { ErrorApi } from '@/api/cliente'
import { RutaProtegida } from '@/auth/RutaProtegida'
import { Acceso } from '@/paginas/Acceso'
import { Cuenta } from '@/paginas/Cuenta'
import { Inicio } from '@/paginas/Inicio'
import { NoEncontrada, Proximamente } from '@/paginas/Sencillas'
import { Layout } from './Layout'

const clienteConsultas = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 60_000,
      // No reintentar errores del cliente (4xx): no se van a arreglar solos.
      retry: (intentos, error) => !(error instanceof ErrorApi && error.estado < 500) && intentos < 2,
    },
  },
})

const enrutador = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { index: true, element: <Inicio /> },
      {
        path: 'practicar',
        lazy: async () => {
          const { Practicar } = await import('@/paginas/Practicar')
          return { Component: Practicar }
        },
      },
      { path: 'examenes', element: <Proximamente titulo="Exámenes" fase={2} /> },
      {
        path: 'estadisticas',
        // Carga diferida: ECharts solo se descarga al abrir las estadísticas.
        lazy: async () => {
          const { Estadisticas } = await import('@/paginas/Estadisticas')
          return { element: <RutaProtegida><Estadisticas /></RutaProtegida> }
        },
      },
      {
        path: 'mis-preguntas',
        lazy: async () => {
          const { ListaPreguntas } = await import('@/paginas/preguntas/ListaPreguntas')
          return { element: <RutaProtegida><ListaPreguntas modo="mias" /></RutaProtegida> }
        },
      },
      {
        path: 'mis-preguntas/:id',
        lazy: async () => {
          const { EditorPregunta } = await import('@/paginas/preguntas/EditorPregunta')
          return { element: <RutaProtegida><EditorPregunta /></RutaProtegida> }
        },
      },
      {
        path: 'admin',
        lazy: async () => {
          const { PanelAdmin } = await import('@/paginas/admin/Panel')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><PanelAdmin /></RutaProtegida> }
        },
      },
      {
        path: 'admin/oposiciones',
        lazy: async () => {
          const { AdminOposiciones } = await import('@/paginas/admin/Oposiciones')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminOposiciones /></RutaProtegida> }
        },
      },
      {
        path: 'admin/oposiciones/:id',
        lazy: async () => {
          const { AdminOposicion } = await import('@/paginas/admin/Oposicion')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminOposicion /></RutaProtegida> }
        },
      },
      {
        path: 'admin/categorias',
        lazy: async () => {
          const { AdminCategorias } = await import('@/paginas/admin/Categorias')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminCategorias /></RutaProtegida> }
        },
      },
      {
        path: 'admin/normas',
        lazy: async () => {
          const { AdminNormas } = await import('@/paginas/admin/Normas')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminNormas /></RutaProtegida> }
        },
      },
      {
        path: 'admin/preguntas',
        lazy: async () => {
          const { ListaPreguntas } = await import('@/paginas/preguntas/ListaPreguntas')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><ListaPreguntas modo="admin" /></RutaProtegida> }
        },
      },
      {
        path: 'admin/preguntas/:id',
        lazy: async () => {
          const { EditorPregunta } = await import('@/paginas/preguntas/EditorPregunta')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><EditorPregunta /></RutaProtegida> }
        },
      },
      {
        path: 'admin/revision',
        lazy: async () => {
          const { Revision } = await import('@/paginas/admin/Revision')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><Revision /></RutaProtegida> }
        },
      },
      {
        path: 'importar',
        lazy: async () => {
          const { Importar } = await import('@/paginas/Importar')
          return { element: <RutaProtegida><Importar /></RutaProtegida> }
        },
      },
      {
        path: 'entrar',
        lazy: async () => {
          const { Entrar } = await import('@/paginas/Entrar')
          return { Component: Entrar }
        },
      },
      { path: 'acceso', element: <Acceso /> },
      { path: 'cuenta', element: <RutaProtegida><Cuenta /></RutaProtegida> },
      { path: '*', element: <NoEncontrada /> },
    ],
  },
])

/** Raíz de la aplicación: caché de datos del servidor y enrutado. */
export function App() {
  return (
    <QueryClientProvider client={clienteConsultas}>
      <RouterProvider router={enrutador} />
    </QueryClientProvider>
  )
}
