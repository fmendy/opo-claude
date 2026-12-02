import { useMutation } from '@tanstack/react-query'
import { NotebookPen } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { anotarMotivo, MOTIVOS_FALLO, type MotivoFallo } from '@/lib/cuaderno'
import { cn } from '@/lib/utils'

/**
 * Tras fallar una pregunta: «¿Por qué has fallado?» con cuatro motivos. Lo elegido va al cuaderno de
 * errores; se puede cambiar pulsando otro.
 */
export function ElegirMotivo({ preguntaId, compacto = false }: { preguntaId: number; compacto?: boolean }) {
  const { t } = useTranslation()
  const anotar = useMutation({ mutationFn: (m: MotivoFallo) => anotarMotivo(preguntaId, m) })
  const elegido = anotar.isSuccess ? anotar.variables : null
  return (
    <div className={cn('space-y-2', !compacto && 'rounded-2xl border border-borde p-3')}>
      <p className="flex items-center gap-2 text-sm font-semibold">
        <NotebookPen aria-hidden className="size-4 text-marca" /> {t('cuaderno.porQue')}
      </p>
      <div role="group" aria-label={t('cuaderno.porQue')} className="flex flex-wrap gap-2">
        {MOTIVOS_FALLO.map((m) => (
          <button
            key={m}
            type="button"
            aria-pressed={elegido === m}
            disabled={anotar.isPending}
            onClick={() => anotar.mutate(m)}
            className={cn(
              'rounded-full border px-3 py-1 text-xs font-semibold',
              elegido === m ? 'border-marca bg-marca-suave' : 'border-borde text-texto-suave hover:bg-superficie-2',
            )}
          >
            {t(`cuaderno.motivos.${m}`)}
          </button>
        ))}
      </div>
      {anotar.isSuccess && (
        <p role="status" className="text-xs text-texto-suave">
          {t('cuaderno.anotado')}{' '}
          <Link to="/repaso/errores" className="font-semibold text-marca underline">
            {t('cuaderno.verCuaderno')}
          </Link>
        </p>
      )}
      {anotar.isError && <p className="text-xs text-fallo">{anotar.error.message}</p>}
    </div>
  )
}
