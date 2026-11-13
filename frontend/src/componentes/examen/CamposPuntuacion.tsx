import { useTranslation } from 'react-i18next'
import { Campo, Entrada } from '@/componentes/ui/formulario'
import type { Puntuacion } from '@/lib/examenes'

/** Duración y puntos por acierto, fallo y blanco. */
export function CamposPuntuacion({ valor, cambiar }: { valor: Puntuacion; cambiar: (p: Puntuacion) => void }) {
  const { t } = useTranslation()
  return (
    <fieldset className="grid gap-3 sm:grid-cols-4">
      <legend className="mb-2 font-bold">{t('examenes.puntuacion')}</legend>
      <Campo etiqueta={t('examenes.duracionMinutos')} ayuda={t('examenes.duracionAyuda')}>
        <Entrada type="number" min={1} max={600} value={valor.duracionMinutos} onChange={(e) => cambiar({ ...valor, duracionMinutos: e.target.value })} />
      </Campo>
      <Campo etiqueta={t('examenes.puntosAcierto')}>
        <Entrada inputMode="decimal" value={valor.puntosAcierto} onChange={(e) => cambiar({ ...valor, puntosAcierto: e.target.value })} />
      </Campo>
      <Campo etiqueta={t('examenes.puntosFallo')} ayuda={t('examenes.puntosFalloAyuda')}>
        <Entrada inputMode="decimal" value={valor.puntosFallo} onChange={(e) => cambiar({ ...valor, puntosFallo: e.target.value })} />
      </Campo>
      <Campo etiqueta={t('examenes.puntosBlanco')}>
        <Entrada inputMode="decimal" value={valor.puntosBlanco} onChange={(e) => cambiar({ ...valor, puntosBlanco: e.target.value })} />
      </Campo>
    </fieldset>
  )
}
