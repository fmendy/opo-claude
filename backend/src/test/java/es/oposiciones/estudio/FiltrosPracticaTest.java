package es.oposiciones.estudio;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Filtros de práctica guardados: con nombre único por usuario (guardar con el mismo nombre lo sustituye),
 * sin las preguntas excluidas de la sesión, con un máximo, aislados entre usuarios y exportados.
 */
class FiltrosPracticaTest extends PruebaIntegracion {

	@Test
	void guardar_listar_sustituir_y_borrar() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion yo = iniciarSesion("filtros-" + s, CodigoRol.OPOSITOR);
		Sesion otro = iniciarSesion("filtros-otro-" + s, CodigoRol.OPOSITOR);

		String r = guardar(yo, "Ley 39 arts. 1-30", """
				{"normaId":5,"articuloDesde":1,"articuloHasta":30,"soloNuevas":true,"excluirIds":[1,2,3]}""")
				.andExpect(status().isOk()).andExpect(jsonPath("$.filtros.normaId").value(5))
				.andExpect(jsonPath("$.filtros.articuloHasta").value(30)).andExpect(jsonPath("$.filtros.soloNuevas").value(true))
				.andExpect(jsonPath("$.filtros.excluirIds").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(r, "$.id")).longValue();
		guardar(yo, "Ley 39 arts. 1-30", "{\"normaId\":5,\"articuloDesde\":31,\"articuloHasta\":60}")
				.andExpect(jsonPath("$.id").value((int) id)).andExpect(jsonPath("$.filtros.articuloDesde").value(31));
		guardar(yo, "Temas 1 y 2", "{\"oposicionId\":3,\"temaIds\":[1,2]}").andExpect(status().isOk());
		mvc.perform(get("/api/v1/filtros-practica").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$", hasSize(2))).andExpect(jsonPath("$[0].nombre").value("Ley 39 arts. 1-30"));

		guardar(yo, "", "{}").andExpect(status().isBadRequest());
		guardar(yo, "<b>x</b>", "{}").andExpect(status().is4xxClientError());
		for (int i = 0; i < ServicioFiltrosPractica.MAXIMO - 2; i++) {
			guardar(yo, "Filtro " + i, "{}").andExpect(status().isOk());
		}
		guardar(yo, "Uno más", "{}").andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("demasiados-filtros"));

		mvc.perform(get("/api/v1/filtros-practica").header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(delete("/api/v1/filtros-practica/{id}", id).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/cuenta/exportacion").param("formato", "JSON").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.filtros_practica", hasSize(ServicioFiltrosPractica.MAXIMO)));
		mvc.perform(delete("/api/v1/filtros-practica/{id}", id).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/filtros-practica")).andExpect(status().isUnauthorized());
	}

	private ResultActions guardar(Sesion s, String nombre, String filtros) throws Exception {
		return mvc.perform(put("/api/v1/filtros-practica").header(HttpHeaders.AUTHORIZATION, s.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"" + nombre + "\",\"filtros\":" + filtros + "}"));
	}
}
