package es.oposiciones.estudio;

import java.time.Instant;

import es.oposiciones.catalogo.ValorFijo;
import jakarta.persistence.Column;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Respuesta de un usuario registrado a una versión concreta de una pregunta. Registro de
 * solo inserción: fuente de todas las estadísticas y de la repetición espaciada. Sin
 * historial Envers (ver migración V7).
 */
@Getter
@Entity
@Table(name = "respuesta_usuario")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RespuestaUsuario {

	/** {@code cat_origen_respuesta}. */
	public enum OrigenRespuesta implements ValorFijo {
		/** Pregunta aleatoria. */
		ALEATORIA(1),
		/** Dentro de un examen (fase 2). */
		EXAMEN(2),
		/** Repaso espaciado (fase 3). */
		REPASO(3);

		private final long id;

		OrigenRespuesta(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link OrigenRespuesta}. */
	@Converter(autoApply = true)
	public static class ConversorOrigen extends ValorFijo.Conversor<OrigenRespuesta> {
		/** Constructor. */
		public ConversorOrigen() {
			super(OrigenRespuesta.class);
		}
	}

	/** {@code cat_canal_respuesta}: por dónde llegó la respuesta. */
	public enum CanalRespuesta implements ValorFijo {
		/** La web. */
		WEB(1),
		/** El bot de Telegram. */
		TELEGRAM(2);

		private final long id;

		CanalRespuesta(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link CanalRespuesta}. */
	@Converter(autoApply = true)
	public static class ConversorCanal extends ValorFijo.Conversor<CanalRespuesta> {
		/** Constructor. */
		public ConversorCanal() {
			super(CanalRespuesta.class);
		}
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "usuario_id")
	private Long usuarioId;

	@Column(name = "pregunta_version_id", nullable = false, updatable = false)
	private Long preguntaVersionId;

	@Column(name = "opcion_id", updatable = false)
	private Long opcionId;

	@Column(name = "acierto", nullable = false, updatable = false)
	private boolean acierto;

	/** {@code null} en las respuestas anteriores a la marca «Dudo» (V33). */
	@Column(name = "dudosa", updatable = false)
	private Boolean dudosa;

	@Column(name = "origen_id", nullable = false, updatable = false)
	private OrigenRespuesta origen;

	@Column(name = "canal_id", nullable = false, updatable = false)
	private CanalRespuesta canal = CanalRespuesta.WEB;

	@Column(name = "intento_id", updatable = false)
	private Long intentoId;

	@Column(name = "tiempo_ms", updatable = false)
	private Integer tiempoMs;

	@Column(name = "fecha", nullable = false, updatable = false)
	private Instant fecha;

	/**
	 * @param usuarioId         usuario
	 * @param preguntaVersionId versión contestada
	 * @param opcionId          opción elegida ({@code null} = en blanco)
	 * @param acierto           si acertó
	 * @param origen            contexto de la respuesta
	 * @param tiempoMs          tiempo empleado
	 * @param fecha             instante
	 */
	public RespuestaUsuario(Long usuarioId, Long preguntaVersionId, Long opcionId, boolean acierto,
			OrigenRespuesta origen, Integer tiempoMs, Instant fecha) {
		this(usuarioId, preguntaVersionId, opcionId, acierto, false, origen, tiempoMs, fecha);
	}

	/**
	 * @param usuarioId         usuario
	 * @param preguntaVersionId versión contestada
	 * @param opcionId          opción elegida ({@code null} = en blanco)
	 * @param acierto           si acertó
	 * @param dudosa            si el usuario marcó que dudaba
	 * @param origen            contexto de la respuesta
	 * @param tiempoMs          tiempo empleado
	 * @param fecha             instante
	 */
	public RespuestaUsuario(Long usuarioId, Long preguntaVersionId, Long opcionId, boolean acierto, boolean dudosa,
			OrigenRespuesta origen, Integer tiempoMs, Instant fecha) {
		this.usuarioId = usuarioId;
		this.preguntaVersionId = preguntaVersionId;
		this.opcionId = opcionId;
		this.acierto = acierto;
		this.dudosa = dudosa;
		this.origen = origen;
		this.tiempoMs = tiempoMs;
		this.fecha = fecha;
	}

	/**
	 * Respuesta dada dentro de un intento de examen.
	 *
	 * @param usuarioId         usuario
	 * @param preguntaVersionId versión contestada
	 * @param opcionId          opción elegida
	 * @param acierto           si acertó
	 * @param dudosa            si el usuario la marcó como dudosa
	 * @param intentoId         intento
	 * @param fecha             instante
	 * @return respuesta con origen EXAMEN
	 */
	public static RespuestaUsuario deExamen(Long usuarioId, Long preguntaVersionId, Long opcionId, boolean acierto,
			boolean dudosa, long intentoId, Instant fecha) {
		RespuestaUsuario r = new RespuestaUsuario(usuarioId, preguntaVersionId, opcionId, acierto, dudosa,
				OrigenRespuesta.EXAMEN, null, fecha);
		r.intentoId = intentoId;
		return r;
	}

	/**
	 * @param canal por dónde llegó (por defecto, la web)
	 * @return la propia respuesta
	 */
	public RespuestaUsuario porCanal(CanalRespuesta canal) {
		this.canal = canal;
		return this;
	}
}
