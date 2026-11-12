package es.oposiciones.pregunta;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Normalización de textos de preguntas (prueba unitaria, sin Spring).
 */
class NormalizadorPreguntaTest {

	@Test
	void ignora_mayusculas_tildes_puntuacion_y_espacios() {
		assertThat(NormalizadorPregunta.normalizar("  ¿La CONSTITUCIÓN,  española?  "))
				.isEqualTo(NormalizadorPregunta.normalizar("la constitucion espanola"));
	}

	@Test
	void conserva_los_simbolos_con_significado() {
		assertThat(NormalizadorPregunta.normalizar("a < c")).isNotEqualTo(NormalizadorPregunta.normalizar("a > c"));
		assertThat(NormalizadorPregunta.normalizar("10 %")).isNotEqualTo(NormalizadorPregunta.normalizar("10 €"));
		assertThat(NormalizadorPregunta.normalizar("-5")).isNotEqualTo(NormalizadorPregunta.normalizar("5"));
	}

	@Test
	void el_hash_no_depende_del_orden_de_las_opciones() {
		assertThat(NormalizadorPregunta.hash("¿Capital?", List.of("Madrid", "Sevilla")))
				.isEqualTo(NormalizadorPregunta.hash("capital", List.of("sevilla.", "MADRID")))
				.hasSize(64);
	}

	@Test
	void detecta_opciones_que_se_refieren_a_otras() {
		assertThat(NormalizadorPregunta.seRefiereAOtras("Todas las anteriores son correctas")).isTrue();
		assertThat(NormalizadorPregunta.seRefiereAOtras("Ninguna de las anteriores")).isTrue();
		assertThat(NormalizadorPregunta.seRefiereAOtras("Todas las respuestas son correctas")).isTrue();
		assertThat(NormalizadorPregunta.seRefiereAOtras("Ninguna ley lo regula")).isFalse();
		assertThat(NormalizadorPregunta.seRefiereAOtras("Las respuestas a) y b)")).isTrue();
		assertThat(NormalizadorPregunta.seRefiereAOtras("La opción C")).isTrue();
		assertThat(NormalizadorPregunta.seRefiereAOtras("El Congreso de los Diputados")).isFalse();
	}
}
