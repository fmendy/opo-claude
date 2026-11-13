package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Cálculo de la racha de días (sin base de datos).
 */
class RachaTest {

	private static final LocalDate HOY = LocalDate.of(2026, 11, 13);

	@Test
	void la_racha_cuenta_hasta_hoy_o_hasta_ayer() {
		assertThat(ServicioProgreso.rachaActual(dias(0, 1, 2), HOY)).isEqualTo(3);
		// Hoy aún no: sigue viva desde ayer
		assertThat(ServicioProgreso.rachaActual(dias(1, 2), HOY)).isEqualTo(2);
		// Un día sin estudiar la rompe
		assertThat(ServicioProgreso.rachaActual(dias(2, 3, 4), HOY)).isZero();
		assertThat(ServicioProgreso.rachaActual(dias(0, 2, 3), HOY)).isEqualTo(1);
		assertThat(ServicioProgreso.rachaActual(dias(), HOY)).isZero();
	}

	@Test
	void mejor_racha() {
		assertThat(ServicioProgreso.mejorRacha(dias())).isZero();
		assertThat(ServicioProgreso.mejorRacha(dias(0, 1, 5, 6, 7, 8, 20))).isEqualTo(4);
		// Cruza el cambio de año
		Map<LocalDate, Integer> m = new HashMap<>();
		m.put(LocalDate.of(2025, 12, 31), 1);
		m.put(LocalDate.of(2026, 1, 1), 1);
		assertThat(ServicioProgreso.mejorRacha(m)).isEqualTo(2);
	}

	private static Map<LocalDate, Integer> dias(int... haceDias) {
		Map<LocalDate, Integer> m = new HashMap<>();
		for (int d : haceDias) {
			m.put(HOY.minusDays(d), 1);
		}
		return m;
	}
}
