import { useTranslation } from 'react-i18next'
import { Tarjeta } from '@/componentes/ui/tarjeta'

/**
 * Política de privacidad y términos de uso (textos aprobados por el propietario). Al cambiar su
 * contenido, sube {@code opo.privacidad.version-politica} para que todos vuelvan a aceptarlo.
 */
export function Legal({ documento }: { documento: 'privacidad' | 'terminos' }) {
  const { t } = useTranslation()
  const secciones = t(`legal.${documento}.secciones`, { returnObjects: true }) as { titulo: string; texto: string }[]
  return (
    <article className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t(`legal.${documento}.titulo`)}</h1>
      <Tarjeta className="space-y-5">
        {secciones.map((s) => (
          <section key={s.titulo} className="space-y-1">
            <h2 className="text-lg font-bold">{s.titulo}</h2>
            <p className="whitespace-pre-line text-sm leading-relaxed">{s.texto}</p>
          </section>
        ))}
      </Tarjeta>
    </article>
  )
}
