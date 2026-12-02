import type { components } from '@/api/esquema'

type PeticionAleatoria = components['schemas']['PeticionAleatoria']

/** Filtros de la práctica tal como los edita la pantalla. */
export interface Filtros {
  oposicionId: number | null
  temaIds: number[]
  categoriaIds: number[]
  incluirDesarrollo: boolean
  /** Practicar las categorías favoritas de este grupo (el servidor las lee en cada sorteo). */
  grupoId: number | null
  /** Solo preguntas que el usuario no ha respondido nunca (con sesión). */
  soloNuevas: boolean
  /** Solo las que citan esta norma y, si se indica, un artículo entre «desde» y «hasta». */
  normaId: number | null
  articuloDesde: number | null
  articuloHasta: number | null
}

export const SIN_FILTROS: Filtros = {
  oposicionId: null,
  temaIds: [],
  categoriaIds: [],
  incluirDesarrollo: false,
  grupoId: null,
  soloNuevas: false,
  normaId: null,
  articuloDesde: null,
  articuloHasta: null,
}

/** Filtros para el servidor (sorteo, cobertura y filtros guardados). */
export function aPeticion(f: Filtros): PeticionAleatoria {
  return {
    oposicionId: f.oposicionId ?? undefined,
    temaIds: f.temaIds,
    categoriaIds: f.categoriaIds,
    incluirDesarrollo: f.incluirDesarrollo,
    grupoId: f.grupoId ?? undefined,
    soloNuevas: f.soloNuevas || undefined,
    normaId: f.normaId ?? undefined,
    articuloDesde: f.articuloDesde ?? undefined,
    articuloHasta: f.articuloHasta ?? undefined,
  }
}

/** Filtros de la pantalla a partir de unos guardados en el servidor. */
export function dePeticion(p: PeticionAleatoria | undefined): Filtros {
  return {
    oposicionId: p?.oposicionId ?? null,
    temaIds: p?.temaIds ?? [],
    categoriaIds: p?.categoriaIds ?? [],
    incluirDesarrollo: p?.incluirDesarrollo ?? false,
    grupoId: p?.grupoId ?? null,
    soloNuevas: p?.soloNuevas ?? false,
    normaId: p?.normaId ?? null,
    articuloDesde: p?.articuloDesde ?? null,
    articuloHasta: p?.articuloHasta ?? null,
  }
}

export function sinFiltros(f: Filtros): boolean {
  return f.oposicionId === null && f.temaIds.length === 0 && f.categoriaIds.length === 0 && f.grupoId === null && f.normaId === null
}

const CLAVE_ULTIMOS = 'opo-ultimos-filtros'

/** Los últimos filtros aplicados en este navegador (comodidad: si no hay almacenamiento, no hay). */
export function leerUltimos(): Filtros | null {
  try {
    const guardado = localStorage.getItem(CLAVE_ULTIMOS)
    return guardado ? { ...SIN_FILTROS, ...(JSON.parse(guardado) as Partial<Filtros>) } : null
  } catch {
    return null
  }
}

export function guardarUltimos(f: Filtros): void {
  try {
    // Las favoritas de un grupo vienen de un enlace concreto: no se recuerdan
    localStorage.setItem(CLAVE_ULTIMOS, JSON.stringify({ ...f, grupoId: null }))
  } catch {
    // Sin almacenamiento (modo privado): no se recuerdan
  }
}
