import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { bloques } from '@/lib/tablas'
import type { PreguntaIntento, Respuestas } from '@/lib/examenes'
import { HojaExamen, IndicePreguntas } from './HojaExamen'
import { ResultadoExamen } from './ResultadoExamen'

const pregunta = (orden: number, seccionId?: number): PreguntaIntento => ({
  orden,
  seccionId,
  preguntaId: orden * 10,
  versionId: orden * 100,
  tipo: 'TEST',
  enunciado: `Pregunta ${orden}`,
  opciones: [
    { id: orden * 1000 + 1, texto: `Uno ${orden}` },
    { id: orden * 1000 + 2, texto: `Dos ${orden}` },
  ],
})

const secciones = [
  { id: 1, numero: 1, titulo: 'Primera parte', obligatorio: true },
  { id: 2, numero: 2, titulo: 'Supuesto I', enunciado: 'Caso de Doña Clara.\n\n| Título | Editorial |\n|---|---|\n| Aranmanoth | Destino |', obligatorio: false },
  { id: 3, numero: 3, titulo: 'Supuesto II', obligatorio: false, puntosAcierto: 3, puntosFallo: 0.75 },
]

function Hoja({ alResponder }: { alResponder: (orden: number, opcion: number | null) => void }) {
  const [respuestas, setRespuestas] = useState<Respuestas>({})
  const [elegidos, setElegidos] = useState<number[]>([])
  return (
    <HojaExamen
      secciones={secciones}
      supuestosAResolver={1}
      preguntas={[pregunta(1, 1), pregunta(2, 2), pregunta(3, 3)]}
      respuestas={respuestas}
      elegidos={elegidos}
      alResponder={(o, v) => {
        alResponder(o, v)
        setRespuestas((r) => ({ ...r, [o]: v }))
      }}
      alElegir={setElegidos}
    />
  )
}

describe('HojaExamen', () => {
  it('marca y desmarca Dudo, lo indica en el índice y lo muestra tras corregir', async () => {
    const alDudar = vi.fn()
    const { rerender } = render(
      <HojaExamen secciones={[]} preguntas={[pregunta(1)]} respuestas={{}} elegidos={[]} alResponder={() => {}} dudosas={new Set()} alDudar={alDudar} />,
    )
    await userEvent.click(screen.getByRole('button', { name: /Dudo/ }))
    expect(alDudar).toHaveBeenCalledWith(1, true)
    rerender(
      <HojaExamen secciones={[]} preguntas={[pregunta(1)]} respuestas={{}} elegidos={[]} alResponder={() => {}} dudosas={new Set([1])} alDudar={alDudar} />,
    )
    expect(screen.getByRole('button', { name: /Dudo/ })).toHaveAttribute('aria-pressed', 'true')
    await userEvent.click(screen.getByRole('button', { name: /Dudo/ }))
    expect(alDudar).toHaveBeenLastCalledWith(1, false)

    // Corregido (sin alResponder): solo la etiqueta
    rerender(<HojaExamen secciones={[]} preguntas={[pregunta(1)]} respuestas={{}} elegidos={[]} dudosas={new Set([1])} />)
    expect(screen.queryByRole('button', { name: /Dudo/ })).toBeNull()
    expect(screen.getByText('Dudabas')).toBeInTheDocument()

    rerender(<IndicePreguntas preguntas={[pregunta(1), pregunta(2)]} respuestas={{ 1: 1001 }} dudosas={new Set([1])} />)
    expect(screen.getByRole('link', { name: /^1 dudosa/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '2 sin responder' })).toBeInTheDocument()
  })

  it('agrupa por sección, pinta la tabla del supuesto y responde por id de opción', async () => {
    const alResponder = vi.fn()
    render(<Hoja alResponder={alResponder} />)

    expect(screen.getByRole('heading', { name: 'Supuesto I' })).toBeInTheDocument()
    // Una sección que puntúa distinto lo indica; las demás, no
    expect(screen.getByText('Cada acierto, 3 puntos; cada error, −0,75')).toBeInTheDocument()
    expect(screen.getAllByText(/^Cada acierto/)).toHaveLength(1)
    expect(screen.getByRole('columnheader', { name: 'Editorial' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Aranmanoth' })).toBeInTheDocument()

    const grupo = screen.getByRole('group', { name: /Pregunta 2/ })
    await userEvent.click(within(grupo).getByRole('radio', { name: /Dos 2/ }))
    expect(alResponder).toHaveBeenCalledWith(2, 2002)
    expect(within(grupo).getByRole('radio', { name: /Dos 2/ })).toBeChecked()

    await userEvent.click(screen.getByRole('button', { name: 'Dejar en blanco' }))
    expect(alResponder).toHaveBeenLastCalledWith(2, null)
  })

  it('solo deja elegir tantos supuestos como hay que resolver', async () => {
    render(<Hoja alResponder={() => {}} />)
    const [primero, segundo] = screen.getAllByRole('checkbox', { name: /Resuelvo este supuesto/ })
    await userEvent.click(primero!)
    expect(primero).toBeChecked()
    expect(segundo).toBeDisabled()
    await userEvent.click(primero!)
    expect(segundo).toBeEnabled()
  })

  it('tras corregir muestra la solución y no deja cambiar la respuesta', () => {
    const corregida: PreguntaIntento = {
      ...pregunta(1),
      opcionElegidaId: 1001,
      solucion: { opcionCorrectaId: 1002, acierto: false, explicacion: 'Lo dice el artículo 57' },
    }
    render(
      <HojaExamen secciones={[]} preguntas={[corregida]} respuestas={{ 1: 1001 }} elegidos={[]} />,
    )
    expect(screen.getByText('No es correcta')).toBeInTheDocument()
    expect(screen.getByText('Lo dice el artículo 57')).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /Uno 1/ })).toBeDisabled()
    expect(screen.getByRole('radio', { name: /Dos 1.*respuesta correcta/ })).toBeInTheDocument()
  })

  it('el índice indica el estado de cada pregunta', () => {
    render(<IndicePreguntas preguntas={[pregunta(1), pregunta(2)]} respuestas={{ 1: 1001 }} />)
    expect(screen.getByRole('link', { name: /1 respondida/ })).toHaveAttribute('href', '#pregunta-1')
    expect(screen.getByRole('link', { name: /2 sin responder/ })).toBeInTheDocument()
  })
})

describe('ResultadoExamen', () => {
  it('muestra la nota y el desglose por sección', () => {
    render(
      <ResultadoExamen
        resultado={{
          aciertos: 22,
          fallos: 68,
          blancos: 0,
          nota: -0.6644,
          notaMaxima: 90,
          tiempoUsadoSeg: 3725,
          secciones: [
            { seccionId: 1, titulo: 'Primera parte', evaluada: true, aciertos: 17, fallos: 53, blancos: 0, nota: -0.6649 },
            { seccionId: 2, titulo: 'Supuesto I', evaluada: false, aciertos: 0, fallos: 0, blancos: 0 },
          ],
        }}
      />,
    )
    // La nota total y la de la primera parte redondean igual
    expect(screen.getAllByText('-0,66')).toHaveLength(2)
    expect(screen.getByText('Tiempo empleado: 1:02:05')).toBeInTheDocument()
    expect(screen.getByRole('row', { name: /Supuesto I \(no evaluado\)/ })).toBeInTheDocument()
  })
})

describe('bloques', () => {
  it('separa párrafos y tablas Markdown', () => {
    expect(bloques('Responda:\n\n| A | B |\n|---|---|\n| 1 | 2 |\nFinal.')).toEqual([
      { tipo: 'parrafo', texto: 'Responda:' },
      { tipo: 'tabla', filas: [['A', 'B'], ['1', '2']] },
      { tipo: 'parrafo', texto: 'Final.' },
    ])
  })
})
