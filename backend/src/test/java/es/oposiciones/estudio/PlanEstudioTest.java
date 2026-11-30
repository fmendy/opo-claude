package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * «Mis oposiciones» y plan de estudio: el temario se reparte por semanas hasta el examen, se marca
 * lo estudiado y, al cambiar la fecha, lo pendiente se vuelve a repartir. Ambos son datos personales
 * que se exportan.
 */
class PlanEstudioTest extends PruebaIntegracion {

	@Test
	void reparte_por_igual_y_en_orden() {
		assertThat(ServicioPlanEstudio.repartir(6, 1, 3)).containsExactly(1, 1, 2, 2, 3, 3);
		assertThat(ServicioPlanEstudio.repartir(2, 4, 7)).containsExactly(4, 6);
		assertThat(ServicioPlanEstudio.repartir(3, 2, 2)).containsExactly(2, 2, 2);
		LocalDate lunes = LocalDate.of(2026, 11, 30);
		assertThat(ServicioPlanEstudio.semana(lunes, lunes.plusDays(6))).isEqualTo(1);
		assertThat(ServicioPlanEstudio.semana(lunes, lunes.plusDays(7))).isEqualTo(2);
		assertThat(ServicioPlanEstudio.semanasEstudio(lunes, lunes.plusWeeks(2), 5)).isEqualTo(1);
	}

	@Test
	void mis_oposiciones_y_plan_de_estudio() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("plan-admin", CodigoRol.ADMINISTRADOR);
		Sesion yo = iniciarSesion("plan-" + s, CodigoRol.OPOSITOR);
		Sesion otro = iniciarSesion("plan-otro-" + s, CodigoRol.OPOSITOR);
		long opo = id(enviar(admin, post("/api/v1/admin/oposiciones"), "{\"titulo\":\"Plan " + s + "\",\"nivel\":\"C2\"}"));
		List<Long> temas = new ArrayList<>();
		for (int i = 1; i <= 6; i++) {
			temas.add(id(enviar(admin, post("/api/v1/admin/temas"),
					"{\"oposicionId\":" + opo + ",\"titulo\":\"Tema " + i + "\",\"orden\":" + i + "}")));
		}
		long conv = id(enviar(admin, post("/api/v1/admin/convocatorias"), "{\"oposicionId\":" + opo + ",\"titulo\":\"Conv " + s + "\"}"));
		StringBuilder temario = new StringBuilder();
		for (int i = 0; i < temas.size(); i++) {
			temario.append(i == 0 ? "" : ",").append("{\"temaId\":").append(temas.get(i)).append(",\"numero\":").append(i + 1)
					.append('}');
		}
		enviar(admin, put("/api/v1/admin/convocatorias/{id}/temas", conv), "{\"temas\":[" + temario + "]}")
				.andExpect(status().isOk());

		// Mis oposiciones
		mvc.perform(get("/api/v1/mis-oposiciones").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		enviar(yo, put("/api/v1/mis-oposiciones"), "{\"oposicionIds\":[" + opo + "," + opo + "]}")
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].nivel").value("C2"));
		enviar(yo, put("/api/v1/mis-oposiciones"), "{\"oposicionIds\":[999999999]}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("oposicion-inexistente"));
		mvc.perform(get("/api/v1/mis-oposiciones")).andExpect(status().isUnauthorized());

		// Plan: 6 temas, examen dentro de 4 semanas completas y 1 de repaso
		LocalDate hoy = LocalDate.now(ZoneId.of("Europe/Madrid"));
		LocalDate examen = hoy.plusWeeks(4);
		String plan = enviar(yo, post("/api/v1/planes-estudio"),
				"{\"convocatoriaId\":%d,\"fechaExamen\":\"%s\",\"semanasRepaso\":1}".formatted(conv, examen))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.resumen.temas").value(6))
				.andExpect(jsonPath("$.resumen.semanaActual").value(1))
				.andExpect(jsonPath("$.resumen.semanas").value(5))
				.andExpect(jsonPath("$.semanas", hasSize(5)))
				.andExpect(jsonPath("$.semanas[4].repaso").value(true))
				.andExpect(jsonPath("$.semanas[4].temas", hasSize(0)))
				.andExpect(jsonPath("$.semanas[0].temas[0].numero").value(1))
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(plan, "$.resumen.id")).longValue();
		List<Integer> semanas = JsonPath.read(plan, "$.semanas[*].temas[*].semana");
		assertThat(semanas).as("4 semanas de estudio para 6 temas").containsExactly(1, 1, 2, 3, 3, 4);

		enviar(yo, post("/api/v1/planes-estudio"),
				"{\"convocatoriaId\":%d,\"fechaExamen\":\"%s\"}".formatted(conv, examen))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("plan-duplicado"));
		enviar(otro, post("/api/v1/planes-estudio"),
				"{\"convocatoriaId\":%d,\"fechaExamen\":\"%s\"}".formatted(conv, hoy))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("fecha-examen-pasada"));

		// Marcar un tema y adelantar el examen: los pendientes se reparten desde esta semana
		enviar(yo, put("/api/v1/planes-estudio/{id}/temas/{tema}", id, temas.get(0)), "{\"completado\":true}")
				.andExpect(status().isOk()).andExpect(jsonPath("$.resumen.completados").value(1));
		String cambiado = enviar(yo, put("/api/v1/planes-estudio/{id}", id),
				"{\"fechaExamen\":\"%s\",\"semanasRepaso\":0}".formatted(hoy.plusWeeks(1)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resumen.completados").value(1))
				.andReturn().getResponse().getContentAsString();
		List<Integer> despues = JsonPath.read(cambiado, "$.semanas[*].temas[*].semana");
		assertThat(despues).hasSize(6).allMatch(n -> n <= 2);

		// Lista, el de otro no se ve, exportación y borrado
		mvc.perform(get("/api/v1/planes-estudio").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$[*].id", hasItem((int) id)));
		mvc.perform(get("/api/v1/planes-estudio/{id}", id).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/cuenta/exportacion").param("formato", "JSON").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.mis_oposiciones[0].titulo").value("Plan " + s))
				.andExpect(jsonPath("$.planes_estudio", hasSize(6)));
		mvc.perform(delete("/api/v1/planes-estudio/{id}", id).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/planes-estudio/{id}", id).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isNotFound());
	}

	private ResultActions enviar(Sesion quien, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, quien.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private static long id(ResultActions r) throws Exception {
		return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
	}
}
