package es.oposiciones.estudio;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * DTO de la motivación ligera: racha, objetivo diario, medallas y progreso por oposición.
 */
public final class ProgresoDtos {

	/** Objetivo diario máximo. */
	public static final int OBJETIVO_MAXIMO = 500;

	private ProgresoDtos() {
	}

	/**
	 * @param activa         si el usuario quiere ver racha, objetivo y medallas
	 * @param objetivoDiario preguntas que quiere responder cada día
	 */
	public record Preferencias(boolean activa, int objetivoDiario) {
	}

	/**
	 * @param activa         si se muestra la motivación
	 * @param objetivoDiario preguntas al día (1 a 500)
	 */
	public record PeticionPreferencias(@NotNull Boolean activa,
			@NotNull @Min(1) @Max(OBJETIVO_MAXIMO) Integer objetivoDiario) {
	}

	/**
	 * @param fecha            día en la zona del usuario
	 * @param respuestas       respuestas de ese día
	 * @param objetivoCumplido si llegó al objetivo diario actual
	 */
	public record Dia(LocalDate fecha, int respuestas, boolean objetivoCumplido) {
	}

	/**
	 * @param codigo  medalla
	 * @param umbral  valor necesario
	 * @param valor   valor actual del usuario (para la barra de progreso)
	 * @param fecha   cuándo se consiguió ({@code null} si aún no)
	 * @param nueva   si se ha conseguido en esta consulta (para celebrarlo)
	 */
	public record Medalla(String codigo, long umbral, long valor, Instant fecha, boolean nueva) {
	}

	/**
	 * @param oposicionId oposición
	 * @param titulo      título
	 * @param acertadas   preguntas visibles acertadas al menos una vez
	 * @param total       preguntas visibles sueltas de test de la oposición
	 * @param porcentaje  acertadas sobre el total (0–100, dos decimales)
	 */
	public record ProgresoOposicion(long oposicionId, String titulo, long acertadas, long total, double porcentaje) {
	}

	/**
	 * Con la motivación desactivada solo se rellenan las preferencias y la zona.
	 *
	 * @param preferencias  preferencias del usuario
	 * @param zona          zona horaria usada para los días
	 * @param hoy           respuestas de hoy
	 * @param racha         días seguidos con alguna respuesta, contando hoy o, si hoy aún no, ayer
	 * @param rachaEnRiesgo hay racha pero hoy todavía no se ha respondido nada
	 * @param mejorRacha    racha más larga
	 * @param semana        últimos 7 días, del más antiguo a hoy
	 * @param medallas      todas las medallas, conseguidas o no
	 * @param oposiciones   progreso en las oposiciones en las que se ha acertado algo
	 */
	public record Progreso(Preferencias preferencias, String zona, Integer hoy, Integer racha, Boolean rachaEnRiesgo,
			Integer mejorRacha, List<Dia> semana, List<Medalla> medallas, List<ProgresoOposicion> oposiciones) {
	}
}
