import { useQuery } from '@tanstack/react-query'
import { api, exigir } from '@/api/cliente'

/** Valores de un catálogo ({@code /catalogos/{nombre}}), en caché para toda la sesión. */
export function useCatalogo(nombre: string) {
  return useQuery({
    queryKey: ['catalogo', nombre],
    staleTime: Infinity,
    queryFn: async () => exigir(await api.GET('/api/v1/catalogos/{nombre}', { params: { path: { nombre } } })),
  })
}
