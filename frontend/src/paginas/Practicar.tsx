import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { TarjetaPregunta, type Correccion, type OpcionPregunta } from '@/componentes/TarjetaPregunta'
import { Etiqueta } from '@/componentes/ui/tarjeta'

interface PreguntaDemo {
  enunciado: string
  opciones: OpcionPregunta[]
  correcta: number
  explicacion: string
  fundamento: string
  metadatos: string[]
}

/** Preguntas de demostración hasta que exista POST /preguntas/aleatoria (fase 1). */
const DEMO: PreguntaDemo[] = [
  {
    enunciado: 'Según la Constitución Española, la forma política del Estado español es:',
    opciones: [
      { id: 3, texto: 'La República parlamentaria' },
      { id: 1, texto: 'La Monarquía parlamentaria' },
      { id: 4, texto: 'La Monarquía constitucional' },
      { id: 2, texto: 'El Estado social y democrático de Derecho' },
    ],
    correcta: 1,
    explicacion:
      'El artículo 1.3 establece que la forma política del Estado español es la Monarquía parlamentaria. "Estado social y democrático de Derecho" es como se constituye España (art. 1.1), no su forma política.',
    fundamento: 'Constitución Española, art. 1.3',
    metadatos: ['Constitución', 'Tema 1', 'Auxiliar Administrativo'],
  },
  {
    enunciado: '¿Cuál es la capital del Estado según la Constitución?',
    opciones: [
      { id: 12, texto: 'Madrid' },
      { id: 11, texto: 'No la fija la Constitución, sino una ley orgánica' },
      { id: 13, texto: 'La que determinen las Cortes Generales cada legislatura' },
    ],
    correcta: 12,
    explicacion: 'El artículo 5 dispone expresamente que la capital del Estado es la villa de Madrid.',
    fundamento: 'Constitución Española, art. 5',
    metadatos: ['Constitución', 'Tema 1'],
  },
]

/** Prototipo de la pantalla de pregunta aleatoria con datos de demostración. */
export function Practicar() {
  const { t } = useTranslation()
  const [indice, setIndice] = useState(0)
  const pregunta = DEMO[indice % DEMO.length]!

  async function corregir(): Promise<Correccion> {
    await new Promise((r) => setTimeout(r, 250))
    return { opcionCorrectaId: pregunta.correcta, explicacion: pregunta.explicacion, fundamento: pregunta.fundamento }
  }

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-3xl font-extrabold">{t('nav.practicar')}</h1>
        <Etiqueta className="bg-acento text-acento-contraste">Demostración</Etiqueta>
      </div>
      <TarjetaPregunta
        key={indice}
        enunciado={pregunta.enunciado}
        opciones={pregunta.opciones}
        metadatos={pregunta.metadatos}
        corregir={corregir}
        alSiguiente={() => setIndice((i) => i + 1)}
      />
    </div>
  )
}
