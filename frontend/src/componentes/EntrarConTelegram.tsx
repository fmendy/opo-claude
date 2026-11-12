import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2, Loader2, RefreshCw, Send } from 'lucide-react'
import QRCode from 'qrcode'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api, ErrorApi, exigir } from '@/api/cliente'
import { Boton } from '@/componentes/ui/boton'

/**
 * Entrar con Telegram (plan §8): pide un enlace al bot, lo muestra (botón y QR para el
 * móvil) y consulta cada 2 s hasta que el usuario confirma en el bot. También puede entrar
 * con el enlace de un solo uso que le manda el bot.
 */
export function EntrarConTelegram({ alEntrar }: { alEntrar: (tokenAcceso: string, tokenRefresco: string) => void }) {
  const { t } = useTranslation()
  const [qr, setQr] = useState<string | null>(null)

  const inicio = useMutation({
    mutationFn: async () => exigir(await api.POST('/api/v1/auth/telegram/iniciar')),
  })
  const token = inicio.data?.token

  const estado = useQuery({
    queryKey: ['telegram', 'estado', token],
    enabled: !!token,
    gcTime: 0,
    retry: false,
    queryFn: async () => exigir(await api.POST('/api/v1/auth/telegram/estado', { body: { token: token! } })),
    refetchInterval: (q) => {
      const e = q.state.data?.estado
      return e === 'CONFIRMADA' || e === 'CADUCADA' ? false : 2000
    },
  })

  const sesion = estado.data?.estado === 'CONFIRMADA' ? estado.data.sesion : undefined
  useEffect(() => {
    if (sesion?.tokenAcceso && sesion.tokenRefresco) alEntrar(sesion.tokenAcceso, sesion.tokenRefresco)
  }, [sesion, alEntrar])

  const enlace = inicio.data?.enlace
  useEffect(() => {
    let vigente = true
    if (enlace) {
      QRCode.toDataURL(enlace, { margin: 1, width: 176 })
        .then((url) => vigente && setQr(url))
        .catch(() => undefined)
    }
    return () => {
      vigente = false
    }
  }, [enlace])

  if (!inicio.data) {
    const noDisponible = inicio.error instanceof ErrorApi && inicio.error.problema.codigo === 'telegram-no-disponible'
    return (
      <div className="space-y-3">
        <Boton tamano="lg" className="w-full" onClick={() => inicio.mutate()} disabled={inicio.isPending}>
          {inicio.isPending ? <Loader2 className="animate-spin" /> : <Send />} {t('acceso.telegram')}
        </Boton>
        <p className="text-sm text-texto-suave">{t('acceso.telegramAyuda')}</p>
        {inicio.isError && (
          <p role="alert" className="text-sm text-fallo">
            {noDisponible ? t('acceso.telegramNoDisponible') : inicio.error.message}
          </p>
        )}
      </div>
    )
  }

  const situacion = estado.data?.estado ?? 'PENDIENTE'
  if (situacion === 'CADUCADA') {
    return (
      <div className="space-y-3">
        <p role="alert" className="text-sm text-fallo">{t('acceso.telegramCaducado')}</p>
        <Boton variante="secundario" onClick={() => inicio.mutate()}>
          <RefreshCw /> {t('acceso.telegramOtraVez')}
        </Boton>
      </div>
    )
  }

  return (
    <div className="space-y-4">
      <Boton comoHijo tamano="lg" className="w-full">
        <a href={enlace} target="_blank" rel="noopener noreferrer">
          <Send /> {t('acceso.abrirTelegram', { bot: inicio.data.bot })}
        </a>
      </Boton>
      <div className="flex flex-col items-center gap-4 sm:flex-row sm:items-start">
        {qr && (
          <img src={qr} width={176} height={176} alt={t('acceso.qr')} className="rounded-xl border border-borde bg-white p-1" />
        )}
        <ol className="list-decimal space-y-1 pl-5 text-sm">
          <li>{t('acceso.pasoAbrir')}</li>
          <li>{t('acceso.pasoIniciar')}</li>
          <li>{t('acceso.pasoConfirmar')}</li>
        </ol>
      </div>
      <p aria-live="polite" className="flex items-center gap-2 text-sm font-semibold text-marca">
        {situacion === 'CONFIRMADA' ? <CheckCircle2 className="size-4" /> : <Loader2 className="size-4 animate-spin" />}
        {situacion === 'ESPERANDO_CONFIRMACION'
          ? t('acceso.esperandoConfirmacion')
          : situacion === 'CONFIRMADA'
            ? t('acceso.entrando')
            : t('acceso.esperandoBot')}
      </p>
    </div>
  )
}
