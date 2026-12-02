import { api, exigir } from '@/api/cliente'

/** Por qué se falla una pregunta (el orden es el de los botones). */
export const MOTIVOS_FALLO = ['NO_LO_SABIA', 'DESPISTE', 'CONFUSION', 'LECTURA'] as const
export type MotivoFallo = (typeof MOTIVOS_FALLO)[number]

/** Anota en el cuaderno de errores por qué se falló una pregunta. */
export async function anotarMotivo(preguntaId: number, motivo: MotivoFallo): Promise<void> {
  const r = await api.PUT('/api/v1/preguntas/{id}/motivo-fallo', { params: { path: { id: preguntaId } }, body: { motivo } })
  // 204 sin cuerpo: solo hay que comprobar el error
  if (r.error !== undefined) exigir(r)
}
