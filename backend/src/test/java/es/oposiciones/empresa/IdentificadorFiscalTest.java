package es.oposiciones.empresa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Validación de NIF, NIE y CIF (sin base de datos).
 */
class IdentificadorFiscalTest {

	@Test
	void normaliza_y_acepta_los_tres_tipos() {
		assertThat(IdentificadorFiscal.exigir(" 12.345.678-z ")).isEqualTo("12345678Z");
		assertThat(IdentificadorFiscal.exigir("x1234567l")).isEqualTo("X1234567L");
		assertThat(IdentificadorFiscal.exigir("B-12345674")).isEqualTo("B12345674");
		// Tipos que llevan letra de control
		assertThat(IdentificadorFiscal.valido("Q1234567D")).isTrue();
	}

	@Test
	void rechaza_control_o_formato_incorrectos() {
		assertThat(IdentificadorFiscal.valido("12345678A")).isFalse();
		assertThat(IdentificadorFiscal.valido("X1234567A")).isFalse();
		assertThat(IdentificadorFiscal.valido("B12345675")).isFalse();
		assertThat(IdentificadorFiscal.valido("B1234567D")).isFalse(); // B exige dígito
		assertThat(IdentificadorFiscal.valido("Q12345674")).isFalse(); // Q exige letra
		assertThat(IdentificadorFiscal.valido("1234")).isFalse();
		assertThatThrownBy(() -> IdentificadorFiscal.exigir(null)).isInstanceOf(ErrorNegocio.class)
				.hasFieldOrPropertyWithValue("codigo", "identificador-fiscal-invalido");
	}
}
