package es.oposiciones.pregunta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Orden aleatorio de las opciones (plan §7.6), sin Spring.
 */
class BarajadorOpcionesTest {

	private static final int BARAJADOS = 40_000;

	private static List<OpcionRespuesta> opciones(boolean ultimaFija) {
		List<OpcionRespuesta> lista = new ArrayList<>();
		lista.add(new OpcionRespuesta(null, 0, "Correcta", true, false));
		lista.add(new OpcionRespuesta(null, 1, "B", false, false));
		lista.add(new OpcionRespuesta(null, 2, "C", false, false));
		lista.add(new OpcionRespuesta(null, 3, "D", false, false));
		if (ultimaFija) {
			lista.add(new OpcionRespuesta(null, 4, "Ninguna de las anteriores", false, true));
		}
		return lista;
	}

	@Test
	void la_correcta_aparece_en_cada_posicion_con_frecuencia_similar() {
		int[] veces = new int[4];
		List<OpcionRespuesta> base = opciones(false);
		for (int i = 0; i < BARAJADOS; i++) {
			List<OpcionRespuesta> barajadas = BarajadorOpciones.barajar(base);
			for (int pos = 0; pos < barajadas.size(); pos++) {
				if (barajadas.get(pos).isCorrecta()) {
					veces[pos]++;
				}
			}
		}
		for (int pos = 0; pos < 4; pos++) {
			// 25 % esperado; con 40 000 muestras la desviación típica es ~0,2 %, así que ±2 % no falla por azar.
			assertThat(veces[pos] / (double) BARAJADOS).as("posición %d", pos).isCloseTo(0.25, within(0.02));
		}
	}

	@Test
	void las_opciones_de_posicion_fija_van_siempre_al_final_y_no_se_pierde_ninguna() {
		List<OpcionRespuesta> base = opciones(true);
		for (int i = 0; i < 500; i++) {
			List<OpcionRespuesta> barajadas = BarajadorOpciones.barajar(base);
			assertThat(barajadas).hasSize(5).containsExactlyInAnyOrderElementsOf(base);
			assertThat(barajadas.getLast().isPosicionFija()).isTrue();
		}
	}

	@Test
	void no_modifica_la_lista_original() {
		List<OpcionRespuesta> base = opciones(false);
		List<OpcionRespuesta> copia = List.copyOf(base);
		BarajadorOpciones.barajar(base);
		assertThat(base).containsExactlyElementsOf(copia);
	}
}
