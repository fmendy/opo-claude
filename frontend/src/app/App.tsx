import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { ErrorApi } from '@/api/cliente'
import { RutaProtegida } from '@/auth/RutaProtegida'
import { Acceso } from '@/paginas/Acceso'
import { Cuenta } from '@/paginas/Cuenta'
import { Entrar } from '@/paginas/Entrar'
import { Inicio } from '@/paginas/Inicio'
import { Practicar } from '@/paginas/Practicar'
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
      { path: 'practicar', element: <Practicar /> },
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
      { path: 'entrar', element: <Entrar /> },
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
