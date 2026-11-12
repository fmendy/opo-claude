package es.oposiciones.desarrollo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;

/**
 * Los datos de demostración pasan todas las validaciones de los servicios, se cargan una
 * sola vez aunque se ejecute de nuevo y cada pregunta enlaza al artículo del BOE.
 */
@TestPropertySource(properties = "opo.datos-demo.habilitado=true")
class DatosDemostracionTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private DatosDemostracion datos;

	@Test
	void carga_oposiciones_temarios_convocatorias_y_preguntas_una_sola_vez() throws Exception {
		long oposiciones = contar("SELECT COUNT(*) FROM oposicion WHERE titulo LIKE 'Cuerpo%Administración%Estado'");
		long temas = contar("SELECT COUNT(*) FROM tema");
		long preguntas = contar("SELECT COUNT(*) FROM pregunta");
		assertThat(oposiciones).isEqualTo(5);
		assertThat(temas).isGreaterThanOrEqualTo(221);
		assertThat(preguntas).isGreaterThanOrEqualTo(176);
		assertThat(contar("SELECT COUNT(*) FROM convocatoria_tema")).isGreaterThanOrEqualTo(221);

		// Idempotente: una segunda ejecución no crea nada
		datos.run(null);
		assertThat(contar("SELECT COUNT(*) FROM tema")).isEqualTo(temas);
		assertThat(contar("SELECT COUNT(*) FROM pregunta")).isEqualTo(preguntas);

		// Las preguntas con fundamento enlazan al artículo exacto del BOE
		assertThat(contar("""
				SELECT COUNT(*) FROM pregunta_fundamento
				 WHERE url NOT LIKE 'https://www.boe.es/buscar/act.php?id=BOE-A-%#%'""")).isZero();
		assertThat(contar("SELECT COUNT(*) FROM pregunta_fundamento")).isGreaterThanOrEqualTo(160);

		// Se puede practicar por oposición y la corrección devuelve el enlace
		long auxiliar = contar("SELECT id FROM oposicion WHERE titulo = 'Cuerpo General Auxiliar de la Administración del Estado'");
		String json = mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON)
				.content("{\"oposicionId\":" + auxiliar + "}")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(json, "$.id")).longValue();
		long version = ((Number) JsonPath.read(json, "$.versionId")).longValue();
		String correccion = mvc.perform(post("/api/v1/preguntas/{id}/corregir", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"versionId\":" + version + "}")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		if (JsonPath.<Integer>read(correccion, "$.fundamentos.length()") > 0) {
			assertThat(JsonPath.<String>read(correccion, "$.fundamentos[0].url")).startsWith("https://");
		}

		// La convocatoria es pública, con sus enlaces y datos
		mvc.perform(get("/api/v1/oposiciones/{id}/convocatorias", auxiliar))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].plazasConvocadas").value(1700));
	}

	private long contar(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}
}
