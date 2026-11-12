import { useQuery } from '@tanstack/react-query'
import { ArrowRight, BookOpenCheck, Shuffle } from 'lucide-react'
import { motion } from 'motion/react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'

/** Portada: accesos rápidos y catálogo de oposiciones (público). */
export function Inicio() {
  const { t } = useTranslation()
  const oposiciones = useQuery({
    queryKey: ['oposiciones'],
    queryFn: async () => exigir(await api.GET('/api/v1/oposiciones', { params: { query: { tamano: 50 } } })),
  })

  return (
    <div className="space-y-10">
      <section className="relative overflow-hidden rounded-[2rem] bg-marca px-6 py-10 text-marca-contraste sm:px-10 sm:py-14">
        <div aria-hidden className="absolute -right-16 -top-16 size-64 rounded-full bg-acento/30 blur-2xl" />
        <div aria-hidden className="absolute -bottom-20 right-24 size-48 rounded-full bg-white/10 blur-xl" />
        <motion.div initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} className="relative max-w-xl">
          <h1 className="text-4xl font-extrabold sm:text-5xl">{t('inicio.titulo')}</h1>
          <p className="mt-3 text-lg opacity-90">{t('inicio.subtitulo')}</p>
          <div className="mt-7 flex flex-wrap gap-3">
            <Boton variante="acento" tamano="lg" comoHijo>
              <Link to="/practicar">
                <Shuffle /> {t('inicio.preguntaAleatoria')}
              </Link>
            </Boton>
            <Boton variante="secundario" tamano="lg" comoHijo className="border-transparent">
              <Link to="/examenes">
                <BookOpenCheck /> {t('inicio.hacerExamen')}
              </Link>
            </Boton>
          </div>
        </motion.div>
      </section>

      <section aria-labelledby="titulo-oposiciones">
        <h2 id="titulo-oposiciones" className="mb-4 text-2xl font-bold">
          {t('inicio.oposiciones')}
        </h2>
        {oposiciones.isPending ? (
          <div className="grid gap-4 sm:grid-cols-2" aria-busy="true" aria-label={t('comun.cargando')}>
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="h-28 animate-pulse rounded-tarjeta bg-superficie-2" />
            ))}
          </div>
        ) : oposiciones.isError ? (
          <Tarjeta className="text-fallo">{t('inicio.errorCarga')}</Tarjeta>
        ) : oposiciones.data.contenido?.length ? (
          <ul className="grid gap-4 sm:grid-cols-2">
            {oposiciones.data.contenido.map((o) => (
              <li key={o.id}>
                <Tarjeta className="group flex h-full items-start justify-between gap-4 transition-transform hover:-translate-y-0.5">
                  <div>
                    <Etiqueta>{o.nivelNombre}</Etiqueta>
                    <h3 className="mt-2 text-lg font-bold">{o.titulo}</h3>
                    {o.descripcion && <p className="mt-1 line-clamp-2 text-sm text-texto-suave">{o.descripcion}</p>}
                  </div>
                  <ArrowRight aria-hidden className="mt-1 shrink-0 text-texto-suave transition-transform group-hover:translate-x-1" />
                </Tarjeta>
              </li>
            ))}
          </ul>
        ) : (
          <Tarjeta className="text-texto-suave">{t('inicio.sinOposiciones')}</Tarjeta>
        )}
      </section>
    </div>
  )
}
