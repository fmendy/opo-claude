package es.oposiciones.estudio;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Estado de repetición espaciada de una pregunta para un usuario (plan §4.6). Datos de uso:
 * sin auditoría (ver migración V13).
 */
@Getter
@Entity
@Table(name = "repaso_pregunta")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RepasoPregunta {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private Long usuarioId;

	@Column(name = "pregunta_id", nullable = false, updatable = false)
	private Long preguntaId;

	@Column(name = "caja", nullable = false)
	private int caja;

	@Column(name = "facilidad", nullable = false, precision = 4, scale = 2)
	private BigDecimal facilidad;

	@Column(name = "intervalo_dias", nullable = false)
	private int intervaloDias;

	@Column(name = "proxima_revision", nullable = false)
	private Instant proximaRevision;

	@Column(name = "aciertos_consecutivos", nullable = false)
	private int aciertosConsecutivos;

	@Column(name = "aciertos", nullable = false)
	private int aciertos;

	@Column(name = "fallos", nullable = false)
	private int fallos;

	@Column(name = "ultimo_acierto", nullable = false)
	private boolean ultimoAcierto;

	@Column(name = "fecha_ultima_respuesta", nullable = false)
	private Instant fechaUltimaRespuesta;

	/**
	 * @param usuarioId  usuario
	 * @param preguntaId pregunta
	 */
	public RepasoPregunta(Long usuarioId, Long preguntaId) {
		this.usuarioId = usuarioId;
		this.preguntaId = preguntaId;
		Leitner.Estado e = Leitner.nueva();
		this.caja = e.caja();
		this.facilidad = e.facilidad();
		this.intervaloDias = e.intervaloDias();
	}

	/**
	 * Aplica una respuesta: nueva caja, facilidad e intervalo, y la próxima revisión.
	 *
	 * @param acierto si acertó
	 * @param ahora   instante de la respuesta
	 */
	public void responder(boolean acierto, Instant ahora) {
		responder(acierto, false, ahora);
	}

	/**
	 * @param acierto si acertó
	 * @param dudosa  si el usuario marcó que dudaba (un acierto dudoso no sube de caja)
	 * @param ahora   instante de la respuesta
	 */
	public void responder(boolean acierto, boolean dudosa, Instant ahora) {
		Leitner.Estado e = Leitner.responder(new Leitner.Estado(caja, facilidad, intervaloDias, aciertosConsecutivos), acierto,
				dudosa);
		this.caja = e.caja();
		this.facilidad = e.facilidad();
		this.intervaloDias = e.intervaloDias();
		this.aciertosConsecutivos = e.aciertosConsecutivos();
		this.proximaRevision = ahora.plus(Duration.ofDays(e.intervaloDias()));
		this.ultimoAcierto = acierto;
		this.fechaUltimaRespuesta = ahora;
		if (acierto) {
			aciertos++;
		} else {
			fallos++;
		}
	}
}
