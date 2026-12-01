package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import es.oposiciones.estudio.Leitner.Estado;

/**
 * Cajas de Leitner con ajuste SM-2 (plan §7.5): un fallo vuelve a la caja 1, un acierto sube.
 */
class LeitnerTest {

	@Test
	void una_pregunta_nueva_acertada_va_a_la_caja_2_y_fallada_a_la_1() {
		Estado acertada = Leitner.responder(Leitner.nueva(), true);
		assertThat(acertada.caja()).isEqualTo(2);
		assertThat(acertada.intervaloDias()).isEqualTo(3);
		assertThat(acertada.facilidad()).isEqualByComparingTo("2.60");

		Estado fallada = Leitner.responder(Leitner.nueva(), false);
		assertThat(fallada.caja()).isEqualTo(1);
		assertThat(fallada.intervaloDias()).isEqualTo(1);
		assertThat(fallada.facilidad()).isEqualByComparingTo("2.30");
	}

	@Test
	void sube_caja_a_caja_con_intervalos_crecientes_y_un_fallo_la_devuelve_a_la_1() {
		Estado e = Leitner.nueva();
		int anterior = 0;
		for (int i = 0; i < 4; i++) {
			e = Leitner.responder(e, true);
			assertThat(e.intervaloDias()).isGreaterThan(anterior);
			anterior = e.intervaloDias();
		}
		assertThat(e.caja()).isEqualTo(5);
		assertThat(e.aciertosConsecutivos()).isEqualTo(4);
		// En la caja 5 cada acierto multiplica el intervalo por la facilidad, con tope de un año
		Estado otra = Leitner.responder(e, true);
		assertThat(otra.caja()).isEqualTo(5);
		assertThat(otra.intervaloDias()).isGreaterThan(e.intervaloDias());
		for (int i = 0; i < 10; i++) {
			otra = Leitner.responder(otra, true);
		}
		assertThat(otra.intervaloDias()).isEqualTo(Leitner.INTERVALO_MAXIMO);

		Estado fallo = Leitner.responder(otra, false);
		assertThat(fallo.caja()).isEqualTo(1);
		assertThat(fallo.intervaloDias()).isEqualTo(1);
		assertThat(fallo.aciertosConsecutivos()).isZero();
	}

	@Test
	void la_facilidad_se_queda_entre_los_limites() {
		Estado e = Leitner.nueva();
		for (int i = 0; i < 20; i++) {
			e = Leitner.responder(e, false);
		}
		assertThat(e.facilidad()).isEqualByComparingTo(Leitner.FACILIDAD_MINIMA);
		for (int i = 0; i < 20; i++) {
			e = Leitner.responder(e, true);
		}
		assertThat(e.facilidad()).isEqualByComparingTo(Leitner.FACILIDAD_MAXIMA);
	}

	@Test
	void una_pregunta_dificil_se_repasa_antes_que_una_facil_en_la_misma_caja() {
		Estado facil = new Estado(2, new BigDecimal("3.00"), 3, 1);
		Estado dificil = new Estado(2, new BigDecimal("1.30"), 3, 1);
		assertThat(Leitner.responder(dificil, true).intervaloDias())
				.isLessThan(Leitner.responder(facil, true).intervaloDias());
	}

	@Test
	void un_acierto_dudoso_se_queda_en_su_caja_y_un_fallo_dudoso_vuelve_a_la_1() {
		Estado e = new Estado(3, new BigDecimal("2.60"), 8, 2);
		Estado dudoso = Leitner.responder(e, true, true);
		assertThat(dudoso.caja()).isEqualTo(3);
		assertThat(dudoso.intervaloDias()).isEqualTo(7);
		assertThat(dudoso.facilidad()).isEqualByComparingTo("2.60");
		assertThat(dudoso.aciertosConsecutivos()).isEqualTo(2);
		assertThat(Leitner.responder(e, false, true)).isEqualTo(Leitner.responder(e, false));
		assertThat(Leitner.responder(e, true, false)).isEqualTo(Leitner.responder(e, true));
	}
}
