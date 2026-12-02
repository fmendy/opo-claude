import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BookMarked, Building2, CalendarCheck, Download, FileUp, Timer, Trash2, Users } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { api, descargarFichero, exigir } from '@/api/cliente'
import { useSesion } from '@/auth/sesion'
import { Boton } from '@/componentes/ui/boton'
import { Campo, Casilla, Entrada, ErrorOperacion } from '@/componentes/ui/formulario'
import { Etiqueta, Tarjeta } from '@/componentes/ui/tarjeta'
import { useCuenta } from '@/lib/cuenta'
import { zonaUsuario } from '@/lib/repaso'
import { ElegirMisOposiciones } from '@/componentes/MisOposiciones'

const claseEnlace =
  'flex items-center gap-3 rounded-tarjeta border border-borde bg-superficie p-4 font-semibold shadow-tarjeta hover:border-marca/50'

/** Datos de la cuenta, accesos a lo propio y derechos RGPD: descargar los datos y borrar la cuenta. */
export function Cuenta() {
  const { t } = useTranslation()
  const cuenta = useCuenta()

  return (
    <div className="mx-auto max-w-xl space-y-4">
      <h1 className="text-3xl font-extrabold">{t('nav.cuenta')}</h1>
      <Tarjeta>
        {cuenta.isPending ? (
          <p>{t('comun.cargando')}</p>
        ) : cuenta.isError ? (
          <p className="text-fallo">{cuenta.error.message}</p>
        ) : (
          <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-3">
            <dt className="text-texto-suave">Nick</dt>
            <dd className="font-semibold">{cuenta.data.nick}</dd>
            <dt className="text-texto-suave">Roles</dt>
            <dd className="flex flex-wrap gap-2">
              {cuenta.data.roles?.map((r) => (
                <Etiqueta key={r}>{r}</Etiqueta>
              ))}
            </dd>
            <dt className="text-texto-suave">Telegram</dt>
            <dd>{cuenta.data.telegram ? 'Vinculado' : 'Sin vincular'}</dd>
          </dl>
        )}
      </Tarjeta>
      <Tarjeta className="space-y-3">
        <p className="text-sm text-texto-suave">{t('misOposiciones.explicacion')}</p>
        <ElegirMisOposiciones />
      </Tarjeta>
      <Link to="/plan" className={claseEnlace}>
        <CalendarCheck aria-hidden className="size-5 text-marca" /> {t('plan.titulo')}
      </Link>
      <Link to="/estudio" className={claseEnlace}>
        <Timer aria-hidden className="size-5 text-marca" /> {t('estudio.titulo')}
      </Link>
      <Link to="/mis-preguntas" className={claseEnlace}>
        <BookMarked aria-hidden className="size-5 text-marca" /> {t('nav.misPreguntas')}
      </Link>
      <Link to="/importar" className={claseEnlace}>
        <FileUp aria-hidden className="size-5 text-marca" /> {t('nav.importar')}
      </Link>
      <Link to="/mis-grupos" className={claseEnlace}>
        <Users aria-hidden className="size-5 text-marca" /> {t('misGrupos.titulo')}
      </Link>
      <Link to="/empresa" className={claseEnlace}>
        <Building2 aria-hidden className="size-5 text-marca" /> {t('empresa.enlaceCuenta')}
      </Link>
      <AvisosTelegram />
      <MisDatos />
      {cuenta.data && <BorrarCuenta nick={cuenta.data.nick ?? ''} />}
    </div>
  )
}

/** Avisos programados por Telegram: plazos, plan semanal, pregunta del día (con su hora) y resumen semanal. */
function AvisosTelegram() {
  const { t } = useTranslation()
  const cliente = useQueryClient()
  const prefs = useQuery({ queryKey: ['preferencias-avisos'], queryFn: async () => exigir(await api.GET('/api/v1/preferencias-avisos')) })
  const fijar = useMutation({
    mutationFn: async (cambio: CambioAvisos) =>
      exigir(
        await api.PUT('/api/v1/preferencias-avisos', {
          body: {
            plazos: cambio.plazos ?? prefs.data?.plazos ?? false,
            planSemanal: cambio.planSemanal ?? prefs.data?.planSemanal ?? false,
            preguntaDiaria: cambio.preguntaDiaria,
            horaPregunta: cambio.horaPregunta,
            resumenSemanal: cambio.resumenSemanal,
            // La hora de la pregunta del día es la del navegador del usuario
            zona: cambio.preguntaDiaria !== undefined || cambio.horaPregunta !== undefined ? zonaUsuario() : undefined,
          },
        }),
      ),
    onSuccess: (p) => cliente.setQueryData(['preferencias-avisos'], p),
  })
  if (!prefs.data) return null
  const p = prefs.data
  return (
    <Tarjeta className="space-y-3">
      <h2 className="text-lg font-bold">{t('avisosTelegram.titulo')}</h2>
      <p className="text-sm text-texto-suave">{t('avisosTelegram.explicacion')}</p>
      <p className="text-sm">{t('avisosTelegram.practicar')}</p>
      <Casilla etiqueta={t('avisosTelegram.plazos')} checked={p.plazos ?? false} disabled={fijar.isPending} onChange={(e) => fijar.mutate({ plazos: e.target.checked })} />
      <Casilla
        etiqueta={t('avisosTelegram.planSemanal')}
        checked={p.planSemanal ?? false}
        disabled={fijar.isPending}
        onChange={(e) => fijar.mutate({ planSemanal: e.target.checked })}
      />
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        <Casilla
          etiqueta={t('avisosTelegram.preguntaDiaria')}
          checked={p.preguntaDiaria ?? false}
          disabled={fijar.isPending}
          onChange={(e) => fijar.mutate({ preguntaDiaria: e.target.checked })}
        />
        {p.preguntaDiaria && (
          <label className="inline-flex items-center gap-2 text-sm">
            {t('avisosTelegram.aLas')}
            <input
              type="time"
              step={60}
              defaultValue={p.horaPregunta ?? '09:00'}
              disabled={fijar.isPending}
              // Se guarda al salir del campo: al escribir, cada valor intermedio («07:03») ya es una hora válida
              onBlur={(e) => {
                if (/^\d{2}:\d{2}$/.test(e.target.value) && e.target.value !== p.horaPregunta) fijar.mutate({ horaPregunta: e.target.value })
              }}
              className="h-9 rounded-lg border border-borde bg-superficie px-2"
            />
          </label>
        )}
      </div>
      <Casilla
        etiqueta={t('avisosTelegram.resumenSemanal')}
        checked={p.resumenSemanal ?? false}
        disabled={fijar.isPending}
        onChange={(e) => fijar.mutate({ resumenSemanal: e.target.checked })}
      />
      {!p.telegram && <p className="text-sm font-semibold text-fallo">{t('avisosTelegram.sinTelegram')}</p>}
      {fijar.isSuccess && <p role="status" className="text-sm text-acierto">{t('avisosTelegram.guardado')}</p>}
      <ErrorOperacion error={fijar.error} />
    </Tarjeta>
  )
}

interface CambioAvisos {
  plazos?: boolean
  planSemanal?: boolean
  preguntaDiaria?: boolean
  horaPregunta?: string
  resumenSemanal?: boolean
}

function MisDatos() {
  const { t } = useTranslation()
  const descargar = useMutation({
    mutationFn: async (formato: 'JSON' | 'CSV') => {
      const fecha = new Date().toISOString().slice(0, 10)
      // Siempre con el visor: un ZIP con los datos y un index.html que los muestra de forma clara
      await descargarFichero(`/api/v1/cuenta/exportacion?formato=${formato}&visor=true`, `mis-datos-${fecha}-${formato.toLowerCase()}.zip`)
    },
  })
  return (
    <Tarjeta className="space-y-3">
      <h2 className="text-lg font-bold">{t('privacidad.misDatos')}</h2>
      <p className="text-sm text-texto-suave">{t('privacidad.explicacionMisDatos')}</p>
      <div className="flex flex-wrap gap-2">
        <Boton variante="secundario" tamano="sm" disabled={descargar.isPending} onClick={() => descargar.mutate('JSON')}>
          <Download /> {t('privacidad.descargarJson')}
        </Boton>
        <Boton variante="secundario" tamano="sm" disabled={descargar.isPending} onClick={() => descargar.mutate('CSV')}>
          <Download /> {t('privacidad.descargarCsv')}
        </Boton>
      </div>
      <p className="text-xs text-texto-suave">
        <Link to="/privacidad" className="underline">
          {t('privacidad.politica')}
        </Link>{' '}
        ·{' '}
        <Link to="/terminos" className="underline">
          {t('privacidad.terminos')}
        </Link>
      </p>
      <ErrorOperacion error={descargar.error} />
    </Tarjeta>
  )
}

function BorrarCuenta({ nick }: { nick: string }) {
  const { t } = useTranslation()
  const navegar = useNavigate()
  const cerrar = useSesion((s) => s.cerrar)
  const [abierto, setAbierto] = useState(false)
  const [confirmacion, setConfirmacion] = useState('')
  const borrar = useMutation({
    mutationFn: async () => {
      const r = await api.DELETE('/api/v1/cuenta', { body: { confirmacion } })
      if (r.error !== undefined) exigir(r)
    },
    onSuccess: () => {
      cerrar()
      void navegar('/', { replace: true, state: { cuentaBorrada: true } })
    },
  })
  return (
    <Tarjeta className="space-y-3 border-fallo/40">
      <h2 className="text-lg font-bold text-fallo">{t('privacidad.borrarCuenta')}</h2>
      <p className="text-sm">{t('privacidad.explicacionBorrar')}</p>
      {!abierto ? (
        <Boton variante="secundario" tamano="sm" className="text-fallo" onClick={() => setAbierto(true)}>
          <Trash2 /> {t('privacidad.quieroBorrar')}
        </Boton>
      ) : (
        <form
          className="space-y-3"
          onSubmit={(e) => {
            e.preventDefault()
            borrar.mutate()
          }}
        >
          <Campo etiqueta={t('privacidad.escribeNick', { nick })}>
            <Entrada value={confirmacion} autoComplete="off" onChange={(e) => setConfirmacion(e.target.value)} />
          </Campo>
          <div className="flex flex-wrap gap-2">
            <Boton type="submit" variante="peligro" disabled={confirmacion !== nick || borrar.isPending}>
              <Trash2 /> {t('privacidad.borrarDefinitivamente')}
            </Boton>
            <Boton type="button" variante="fantasma" onClick={() => setAbierto(false)}>
              {t('formulario.cancelar')}
            </Boton>
          </div>
          <ErrorOperacion error={borrar.error} />
        </form>
      )}
    </Tarjeta>
  )
}
