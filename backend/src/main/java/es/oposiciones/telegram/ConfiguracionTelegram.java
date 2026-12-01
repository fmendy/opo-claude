package es.oposiciones.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

import es.oposiciones.telegram.PropiedadesTelegram.Modo;
import es.oposiciones.telegram.TiposTelegram.Actualizacion;

/**
 * Arranque del bot según {@code opo.telegram.modo}: en POLLING un hilo virtual pregunta a
 * Telegram sin parar (sin URL pública, para desarrollo); en WEBHOOK se registra la URL
 * pública al arrancar y Telegram llama a {@code /api/v1/telegram/webhook}.
 */
@Configuration
public class ConfiguracionTelegram {

	private static final Logger LOG = LoggerFactory.getLogger(ConfiguracionTelegram.class);

	/**
	 * @param propiedades configuración
	 * @return cliente de la Bot API
	 */
	@Bean
	@ConditionalOnMissingBean
	ClienteTelegram clienteTelegram(PropiedadesTelegram propiedades) {
		return new ClienteTelegramHttp(propiedades);
	}

	/**
	 * @param propiedades configuración
	 * @param cliente     Bot API
	 * @param bot         conversación
	 * @return sondeo (solo hace algo en modo POLLING)
	 */
	@Bean
	SondeoTelegram sondeoTelegram(PropiedadesTelegram propiedades, ClienteTelegram cliente, ServicioBot bot) {
		return new SondeoTelegram(propiedades, cliente, bot);
	}

	/**
	 * Registra el webhook al arrancar en modo WEBHOOK.
	 *
	 * @param evento      aplicación lista
	 */
	@EventListener
	void alArrancar(ApplicationReadyEvent evento) {
		PropiedadesTelegram p = evento.getApplicationContext().getBean(PropiedadesTelegram.class);
		if (p.activo()) {
			try {
				evento.getApplicationContext().getBean(ClienteTelegram.class).fijarComandos(ServicioPracticaBot.COMANDOS);
			} catch (RuntimeException e) {
				LOG.warn("No se han podido fijar los comandos del bot: {}", e.getMessage());
			}
		}
		if (!p.activo()) {
			LOG.info("Acceso por Telegram desactivado (sin token o modo DESACTIVADO)");
		} else if (p.modo() == Modo.WEBHOOK) {
			if (p.urlWebhook() == null || p.secretoWebhook() == null || p.secretoWebhook().length() < 16) {
				LOG.error("Modo WEBHOOK sin opo.telegram.url-webhook o con secreto de menos de 16 caracteres");
				return;
			}
			try {
				evento.getApplicationContext().getBean(ClienteTelegram.class).fijarWebhook(p.urlWebhook(),
						p.secretoWebhook());
				LOG.info("Webhook de Telegram registrado en {}", p.urlWebhook());
			} catch (RuntimeException e) {
				LOG.error("No se ha podido registrar el webhook de Telegram: {}", e.getMessage());
			}
		}
	}

	/**
	 * Sondeo largo de {@code getUpdates} en un hilo virtual. Si falla (sin red, token mal),
	 * espera y reintenta sin tumbar la aplicación.
	 */
	public static class SondeoTelegram implements SmartLifecycle {

		private static final int ESPERA_SERVIDOR = 25;

		private final PropiedadesTelegram propiedades;
		private final ClienteTelegram cliente;
		private final ServicioBot bot;
		private volatile boolean enMarcha;
		private Thread hilo;

		SondeoTelegram(PropiedadesTelegram propiedades, ClienteTelegram cliente, ServicioBot bot) {
			this.propiedades = propiedades;
			this.cliente = cliente;
			this.bot = bot;
		}

		@Override
		public void start() {
			if (!propiedades.activo() || propiedades.modo() != Modo.POLLING) {
				return;
			}
			enMarcha = true;
			hilo = Thread.ofVirtual().name("telegram-sondeo").start(this::bucle);
			LOG.info("Bot de Telegram @{} escuchando por sondeo", propiedades.bot());
		}

		private void bucle() {
			long desde = 0;
			boolean webhookQuitado = false;
			while (enMarcha) {
				try {
					if (!webhookQuitado) {
						cliente.quitarWebhook();
						webhookQuitado = true;
					}
					for (Actualizacion a : cliente.recibir(desde, ESPERA_SERVIDOR)) {
						desde = Math.max(desde, a.idActualizacion() + 1);
						bot.procesar(a);
					}
				} catch (RuntimeException e) {
					if (!enMarcha) {
						return;
					}
					LOG.warn("Sondeo de Telegram: {}. Reintento en 5 s", e.getMessage());
					try {
						Thread.sleep(5_000);
					} catch (InterruptedException ie) {
						Thread.currentThread().interrupt();
						return;
					}
				}
			}
		}

		@Override
		public void stop() {
			enMarcha = false;
			if (hilo != null) {
				hilo.interrupt();
			}
		}

		@Override
		public boolean isRunning() {
			return enMarcha;
		}
	}
}
