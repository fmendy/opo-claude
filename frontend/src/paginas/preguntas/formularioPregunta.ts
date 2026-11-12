import type { TFunction } from 'i18next'
import type { components } from '@/api/esquema'
import type { NormaElegida } from '@/componentes/editor/SelectorNorma'
import type { TemaElegido } from '@/componentes/editor/SelectorTemas'

type Detalle = components['schemas']['PreguntaDetalle']
type Peticion = components['schemas']['PreguntaPeticion']

/** Modelo del formulario de pregunta y su conversión desde y hacia la API. */
export interface Opcion {
  texto: string
  correcta: boolean
  posicionFija: boolean
}
export interface Fundamento {
  norma: NormaElegida | null
  articulo: string
  url: string
}
export interface FormularioPregunta {
  tipo: 'TEST' | 'DESARROLLO'
  enunciado: string
  explicacion: string
  opciones: Opcion[]
  temas: TemaElegido[]
  categoriaIds: number[]
  origen: string
  detalleOrigen: string
  fundamentos: Fundamento[]
  publicar: boolean
}

export const MIN_OPCIONES = 2
export const MAX_OPCIONES = 6

export const formularioVacio = (): FormularioPregunta => ({
  tipo: 'TEST',
  enunciado: '',
  explicacion: '',
  opciones: [0, 1, 2, 3].map((i) => ({ texto: '', correcta: i === 0, posicionFija: false })),
  temas: [],
  categoriaIds: [],
  origen: 'PROPIA',
  detalleOrigen: '',
  fundamentos: [],
  publicar: false,
})

export function desdeDetalle(d: Detalle): FormularioPregunta {
  return {
    tipo: d.tipo === 'DESARROLLO' ? 'DESARROLLO' : 'TEST',
    enunciado: d.enunciado ?? '',
    explicacion: d.explicacion ?? '',
    opciones: (d.opciones ?? []).map((o) => ({ texto: o.texto ?? '', correcta: !!o.correcta, posicionFija: !!o.posicionFija })),
    temas: (d.temas ?? []).map((tm) => ({ id: tm.id!, titulo: tm.titulo ?? '', oposicion: tm.oposicionTitulo ?? '' })),
    categoriaIds: (d.categorias ?? []).map((c) => c.id!),
    origen: d.origen ?? 'PROPIA',
    detalleOrigen: d.detalleOrigen ?? '',
    fundamentos: (d.fundamentos ?? []).map((f) => ({
      norma: { id: f.normaId!, titulo: f.normaTitulo ?? '' },
      articulo: f.articulo ?? '',
      url: f.url ?? '',
    })),
    publicar: false,
  }
}

/** Problemas que se ven sin preguntar al servidor (el servidor valida igualmente todo). */
export function problemas(f: FormularioPregunta, t: TFunction): string[] {
  const p: string[] = []
  if (f.enunciado.trim().length < 10) p.push(t('editor.problemas.enunciado'))
  if (f.tipo === 'TEST') {
    const llenas = f.opciones.filter((o) => o.texto.trim())
    if (llenas.length < MIN_OPCIONES || llenas.length !== f.opciones.length) p.push(t('editor.problemas.opciones'))
    if (f.opciones.filter((o) => o.correcta).length !== 1) p.push(t('editor.problemas.correcta'))
  }
  if (f.fundamentos.some((x) => !x.norma)) p.push(t('editor.problemas.norma'))
  if (f.fundamentos.some((x) => x.url && !/^https?:\/\/\S+$/.test(x.url))) p.push(t('editor.problemas.url'))
  return p
}

export function aPeticion(f: FormularioPregunta, version?: number): Peticion {
  return {
    tipo: f.tipo,
    enunciado: f.enunciado.trim(),
    explicacion: f.explicacion.trim() || undefined,
    opciones: f.tipo === 'TEST' ? f.opciones.map((o) => ({ ...o, texto: o.texto.trim() })) : [],
    temaIds: f.temas.map((tm) => tm.id),
    categoriaIds: f.categoriaIds,
    origen: f.origen,
    detalleOrigen: f.detalleOrigen.trim() || undefined,
    fundamentos: f.fundamentos.map((x) => ({
      normaId: x.norma!.id,
      articulo: x.articulo.trim() || undefined,
      url: x.url.trim() || undefined,
    })),
    publicar: version === undefined ? f.publicar : undefined,
    version,
  }
}
