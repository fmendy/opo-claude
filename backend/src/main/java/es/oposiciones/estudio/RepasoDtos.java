package es.oposiciones.estudio;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import es.oposiciones.pregunta.PracticaDtos.PreguntaPractica;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO de la repetición espaciada (plan §7.5).
 */
public final class RepasoDtos {

	private RepasoDtos() {
	}

	/**
	 * @param fecha     día (en la zona del usuario)
	 * @param preguntas preguntas que tocan ese día
	 */
	public record DiaRepaso(LocalDate fecha, long preguntas) {
	}

	/**
	 * @param pendientesHoy preguntas que tocan hoy (incluye las atrasadas)
	 * @param falladas      preguntas cuya última respuesta fue un fallo
	 * @param marcadas      preguntas marcadas por el usuario
	 * @param total         preguntas en el sistema de repaso
	 * @param cajas         preguntas en cada caja (1 a 5)
	 * @param proximosDias  previsión de los próximos 7 días (sin hoy)
	 * @param lentas        preguntas en las que tarda bastante más que en el resto (1,5 veces su tiempo medio)
	 * @param tiempoMedioMs su tiempo medio por respuesta ({@code null} si no se ha medido)
	 * @param limiteDiario  tope de preguntas de repaso al día ({@code null} = sin tope)
	 * @param hechasHoy     preguntas respondidas hoy en el repaso
	 * @param diasParaPonerseAlDia con el tope, días que tardaría en vaciar lo pendiente hoy ({@code null} sin tope
	 *                      o sin pendientes)
	 */
	public record ResumenRepaso(long pendientesHoy, long falladas, long marcadas, long total, List<Long> cajas,
			List<DiaRepaso> proximosDias, long lentas, Long tiempoMedioMs, Integer limiteDiario, long hechasHoy,
			Integer diasParaPonerseAlDia) {
	}

	/**
	 * @param limiteDiario preguntas de repaso al día como mucho ({@code null} = sin tope)
	 * @param soloFallos   si solo entran en el repaso las falladas, en blanco o dudosas (las acertadas fuera
	 *                     del repaso no entran)
	 */
	public record PreferenciasRepaso(Integer limiteDiario, boolean soloFallos) {
	}

	/**
	 * @param limiteDiario preguntas de repaso al día como mucho (vacío = sin tope)
	 * @param soloFallos   si solo entran las falladas, en blanco o dudosas
	 */
	public record PeticionPreferenciasRepaso(@Min(1) @Max(1000) Integer limiteDiario, @NotNull Boolean soloFallos) {
	}

	/**
	 * @param modo        HOY (por defecto), FALLADAS, MARCADAS o LENTAS (las que más le cuestan)
	 * @param oposicionId oposición (opcional)
	 * @param excluirIds  preguntas ya vistas en esta sesión
	 * @param zona        zona horaria IANA del usuario (por defecto Europe/Madrid)
	 * @param ignorarLimite seguir aunque se haya llegado al tope diario (solo en HOY)
	 */
	public record PeticionRepaso(String modo, Long oposicionId, @Size(max = 200) Set<Long> excluirIds, String zona,
			Boolean ignorarLimite) {

		/**
		 * @param modo        modo
		 * @param oposicionId oposición
		 * @param excluirIds  preguntas ya vistas
		 * @param zona        zona horaria
		 */
		public PeticionRepaso(String modo, Long oposicionId, Set<Long> excluirIds, String zona) {
			this(modo, oposicionId, excluirIds, zona, null);
		}
	}

	/**
	 * @param pregunta   pregunta con las opciones barajadas
	 * @param caja       caja actual
	 * @param pendientes preguntas que quedan en este modo (incluida esta)
	 */
	public record PreguntaRepaso(PreguntaPractica pregunta, int caja, long pendientes) {
	}

	/**
	 * Estado de repaso de una pregunta tras corregirla.
	 *
	 * @param caja            caja nueva
	 * @param intervaloDias   días hasta la próxima revisión
	 * @param proximaRevision cuándo toca
	 */
	public record EstadoRepaso(int caja, int intervaloDias, Instant proximaRevision) {

		static EstadoRepaso de(RepasoPregunta r) {
			return r == null ? null : new EstadoRepaso(r.getCaja(), r.getIntervaloDias(), r.getProximaRevision());
		}
	}
}
