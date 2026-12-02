import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { ErrorApi } from '@/api/cliente'
import { RutaProtegida } from '@/auth/RutaProtegida'
import { Acceso } from '@/paginas/Acceso'
import { Cuenta } from '@/paginas/Cuenta'
import { Inicio } from '@/paginas/Inicio'
import { NoEncontrada } from '@/paginas/Sencillas'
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
      {
        path: 'examenes',
        lazy: async () => {
          const { Catalogo } = await import('@/paginas/examenes/Catalogo')
          return { Component: Catalogo }
        },
      },
      {
        path: 'examenes/oficiales/:id',
        lazy: async () => {
          const { DetalleOficial } = await import('@/paginas/examenes/Detalle')
          return { Component: DetalleOficial }
        },
      },
      {
        path: 'examenes/plantillas/nueva',
        lazy: async () => {
          const { EditorPlantilla } = await import('@/paginas/examenes/EditorPlantilla')
          return { element: <RutaProtegida><EditorPlantilla /></RutaProtegida> }
        },
      },
      {
        path: 'examenes/plantillas/:id',
        lazy: async () => {
          const { DetallePlantilla } = await import('@/paginas/examenes/Detalle')
          return { Component: DetallePlantilla }
        },
      },
      {
        path: 'examenes/plantillas/:id/editar',
        lazy: async () => {
          const { EditorPlantilla } = await import('@/paginas/examenes/EditorPlantilla')
          return { element: <RutaProtegida><EditorPlantilla /></RutaProtegida> }
        },
      },
      {
        path: 'examenes/crear',
        lazy: async () => {
          const { Generador } = await import('@/paginas/examenes/Generador')
          return { element: <RutaProtegida><Generador /></RutaProtegida> }
        },
      },
      {
        path: 'examenes/intentos/:id',
        lazy: async () => {
          const { Realizar } = await import('@/paginas/examenes/Realizar')
          return { element: <RutaProtegida><Realizar /></RutaProtegida> }
        },
      },
      {
        path: 'examenes/sin-sesion/:tipo/:id',
        lazy: async () => {
          const { RealizarSinSesion } = await import('@/paginas/examenes/RealizarSinSesion')
          return { Component: RealizarSinSesion }
        },
      },
      {
        path: 'admin/examenes',
        lazy: async () => {
          const { AdminExamenes } = await import('@/paginas/admin/Examenes')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminExamenes /></RutaProtegida> }
        },
      },
      {
        path: 'admin/examenes/:id',
        lazy: async () => {
          const { AdminExamen } = await import('@/paginas/admin/Examenes')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminExamen /></RutaProtegida> }
        },
      },
      {
        path: 'estadisticas',
        // Carga diferida: ECharts solo se descarga al abrir las estadísticas.
        lazy: async () => {
          const { Estadisticas } = await import('@/paginas/Estadisticas')
          return { element: <RutaProtegida><Estadisticas /></RutaProtegida> }
        },
      },
      {
        path: 'repaso',
        lazy: async () => {
          const { Repaso } = await import('@/paginas/Repaso')
          return { element: <RutaProtegida><Repaso /></RutaProtegida> }
        },
      },
      {
        path: 'estudio',
        lazy: async () => {
          const { TiempoEstudio } = await import('@/paginas/TiempoEstudio')
          return { element: <RutaProtegida><TiempoEstudio /></RutaProtegida> }
        },
      },
      {
        path: 'progreso',
        lazy: async () => {
          const { Progreso } = await import('@/paginas/Progreso')
          return { element: <RutaProtegida><Progreso /></RutaProtegida> }
        },
      },
      {
        path: 'repaso/guardadas',
        lazy: async () => {
          const { Guardadas } = await import('@/paginas/Guardadas')
          return { element: <RutaProtegida><Guardadas /></RutaProtegida> }
        },
      },
      {
        path: 'repaso/errores',
        lazy: async () => {
          const { CuadernoErrores } = await import('@/paginas/CuadernoErrores')
          return { element: <RutaProtegida><CuadernoErrores /></RutaProtegida> }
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
        path: 'admin/dificultad',
        lazy: async () => {
          const { AdminDificultad } = await import('@/paginas/admin/Dificultad')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminDificultad /></RutaProtegida> }
        },
      },
      {
        path: 'admin/empresas',
        lazy: async () => {
          const { AdminEmpresas } = await import('@/paginas/admin/Empresas')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminEmpresas /></RutaProtegida> }
        },
      },
      {
        path: 'empresa',
        lazy: async () => {
          const { MiEmpresa } = await import('@/paginas/Empresa')
          return { element: <RutaProtegida><MiEmpresa /></RutaProtegida> }
        },
      },
      {
        path: 'empresa/:empresaId/preguntas',
        lazy: async () => {
          const { PreguntasEmpresa } = await import('@/paginas/PreguntasEmpresa')
          return { element: <RutaProtegida><PreguntasEmpresa /></RutaProtegida> }
        },
      },
      {
        path: 'grupos/:id',
        lazy: async () => {
          const { FichaGrupo } = await import('@/paginas/Grupo')
          return { element: <RutaProtegida><FichaGrupo /></RutaProtegida> }
        },
      },
      {
        path: 'mis-grupos',
        lazy: async () => {
          const { MisGrupos } = await import('@/paginas/MisGrupos')
          return { element: <RutaProtegida><MisGrupos /></RutaProtegida> }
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
      {
        path: 'retirada',
        lazy: async () => {
          const { SolicitudRetirada } = await import('@/paginas/SolicitudRetirada')
          return { Component: SolicitudRetirada }
        },
      },
      {
        path: 'admin/retiradas',
        lazy: async () => {
          const { AdminRetiradas } = await import('@/paginas/admin/Retiradas')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminRetiradas /></RutaProtegida> }
        },
      },
      {
        path: 'oposiciones',
        lazy: async () => {
          const { CatalogoOposiciones } = await import('@/paginas/Oposiciones')
          return { Component: CatalogoOposiciones }
        },
      },
      {
        path: 'oposiciones/:id',
        lazy: async () => {
          const { FichaOposicion } = await import('@/paginas/Oposiciones')
          return { Component: FichaOposicion }
        },
      },
      {
        path: 'contacto',
        lazy: async () => {
          const { Contacto } = await import('@/paginas/Contacto')
          return { Component: Contacto }
        },
      },
      {
        path: 'admin/contacto',
        lazy: async () => {
          const { AdminContacto } = await import('@/paginas/admin/Contacto')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminContacto /></RutaProtegida> }
        },
      },
      {
        path: 'admin/paquetes',
        lazy: async () => {
          const { AdminPaquetes } = await import('@/paginas/admin/Paquetes')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminPaquetes /></RutaProtegida> }
        },
      },
      {
        path: 'plan',
        lazy: async () => {
          const { PlanesEstudio } = await import('@/paginas/Plan')
          return { element: <RutaProtegida><PlanesEstudio /></RutaProtegida> }
        },
      },
      {
        path: 'plan/:id',
        lazy: async () => {
          const { PlanEstudio } = await import('@/paginas/Plan')
          return { element: <RutaProtegida><PlanEstudio /></RutaProtegida> }
        },
      },
      {
        path: 'admin/avisos',
        lazy: async () => {
          const { AdminAvisos } = await import('@/paginas/admin/Avisos')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminAvisos /></RutaProtegida> }
        },
      },
      {
        path: 'admin/usuarios',
        lazy: async () => {
          const { AdminUsuarios } = await import('@/paginas/admin/Usuarios')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminUsuarios /></RutaProtegida> }
        },
      },
      {
        path: 'admin/enlaces',
        lazy: async () => {
          const { AdminEnlaces } = await import('@/paginas/admin/Enlaces')
          return { element: <RutaProtegida rol="ADMINISTRADOR"><AdminEnlaces /></RutaProtegida> }
        },
      },
      {
        path: 'privacidad',
        lazy: async () => {
          const { Legal } = await import('@/paginas/Legal')
          return { element: <Legal documento="privacidad" /> }
        },
      },
      {
        path: 'terminos',
        lazy: async () => {
          const { Legal } = await import('@/paginas/Legal')
          return { element: <Legal documento="terminos" /> }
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
