package es.oposiciones.telegram;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.telegram.PropiedadesTelegram.Modo;
import es.oposiciones.telegram.TiposTelegram.Actualizacion;
import es.oposiciones.usuario.acceso.ServicioAccesoTelegram;
import es.oposiciones.usuario.acceso.ServicioAccesoTelegram.Estado;
import es.oposiciones.usuario.acceso.ServicioAccesoTelegram.Vinculacion;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Entrada por Telegram para la web ({@code /auth/telegram/*}) y webhook del bot.
 */
@RestController
@Tag(name = "Acceso")
public class ControladorTelegram {

	private final PropiedadesTelegram propiedades;
	private final ServicioAccesoTelegram acceso;
	private final ServicioBot bot;

	/**
	 * @param propiedades configuración del bot
	 * @param acceso      casos de uso del acceso por Telegram
	 * @param bot         conversación del bot
	 */
	public ControladorTelegram(PropiedadesTelegram propiedades, ServicioAccesoTelegram acceso, ServicioBot bot) {
		this.propiedades = propiedades;
		this.acceso = acceso;
		this.bot = bot;
	}

	/**
	 * @param token  token de vinculación (se envía al consultar el estado)
	 * @param enlace enlace que abre el bot con el token
	 * @param bot    nombre del bot
	 * @param caduca caducidad (5 minutos)
	 */
	public record InicioTelegram(String token, String enlace, String bot, Instant caduca) {
	}

	/**
	 * @param token token de vinculación
	 */
	public record PeticionEstado(@NotBlank @Size(max = 100) String token) {
	}

	/**
	 * @param peticion petición (para la IP)
	 * @return token de vinculación y enlace al bot
	 */
	@PostMapping("/api/v1/auth/telegram/iniciar")
	@Operation(operationId = "iniciarTelegram", summary = "Empieza el acceso por Telegram: devuelve el enlace al bot")
	public InicioTelegram iniciar(HttpServletRequest peticion) {
		if (!propiedades.activo()) {
			throw new ErrorNegocio(HttpStatus.SERVICE_UNAVAILABLE, "telegram-no-disponible",
					"El acceso por Telegram no está disponible ahora mismo.");
		}
		Vinculacion v = acceso.iniciar(peticion.getRemoteAddr());
		String enlace = "https://t.me/" + propiedades.bot() + "?start=" + URLEncoder.encode(v.token(), StandardCharsets.UTF_8);
		return new InicioTelegram(v.token(), enlace, propiedades.bot(), v.caduca());
	}

	/**
	 * La web consulta cada pocos segundos. Va por POST para que el token no quede en los
	 * registros de acceso.
	 *
	 * @param peticion token
	 * @param agente   User-Agent
	 * @return estado; con la sesión cuando el usuario ha confirmado en el bot
	 */
	@PostMapping("/api/v1/auth/telegram/estado")
	@Operation(operationId = "estadoTelegram", summary = "Estado del acceso por Telegram; entrega la sesión al confirmarse")
	public Estado estado(@Valid @RequestBody PeticionEstado peticion,
			@RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String agente) {
		return acceso.estado(peticion.token(), agente);
	}

	/**
	 * Webhook de Telegram. Solo existe en modo WEBHOOK y exige el secreto acordado al
	 * registrarlo; responde siempre 200 una vez aceptado para que Telegram no reintente.
	 *
	 * @param secreto      cabecera con el secreto
	 * @param actualizacion actualización
	 * @return 200, o 404 si el webhook no está activo o el secreto no coincide
	 */
	@Hidden
	@PostMapping("/api/v1/telegram/webhook")
	public ResponseEntity<Void> webhook(
			@RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secreto,
			@RequestBody Actualizacion actualizacion) {
		String esperado = propiedades.secretoWebhook();
		if (!propiedades.activo() || propiedades.modo() != Modo.WEBHOOK || esperado == null || secreto == null
				|| !MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8), secreto.getBytes(StandardCharsets.UTF_8))) {
			return ResponseEntity.notFound().build();
		}
		bot.procesar(actualizacion);
		return ResponseEntity.ok().build();
	}
}
