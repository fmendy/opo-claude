package es.oposiciones.estudio;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Estadísticas del usuario (plan §7.3): cifras por categoría, tema y oposición, media de
 * todos los usuarios, evolución en la zona horaria del usuario y aislamiento entre usuarios.
 * En el perfil de pruebas la media exige 3 usuarios distintos.
 */
class EstadisticasTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion admin;
	private Sesion ana;
	private String sufijo;
	private long opo;
	private long otraOpo;
	private long temaA;
	private long temaB;
	private long categoria;
	private long q1;
	private long q2;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-estadisticas", CodigoRol.ADMINISTRADOR);
		String n = String.valueOf(System.nanoTime());
		sufijo = n.substring(n.length() - 9);
		ana = iniciarSesion("ana-" + sufijo, CodigoRol.OPOSITOR);
		opo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Estadisticas " + sufijo + "\",\"nivel\":\"C1\"}");
		otraOpo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Sin respuestas " + sufijo + "\",\"nivel\":\"A1\"}");
		temaA = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema A\"}");
		temaB = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema B\"}");
		categoria = crear("/api/v1/admin/categorias", "{\"nombre\":\"Constitucional " + sufijo + "\"}");
		// q1 está en los dos temas de la misma oposición: en la oposición cuenta una sola vez
		q1 = pregunta("Primera " + sufijo, "[" + temaA + "," + temaB + "]", "[" + categoria + "]");
		q2 = pregunta("Segunda " + sufijo, "[" + temaB + "]", "[]");
	}

	@Test
	void cifras_por_categoria_tema_y_oposicion() throws Exception {
		responder(ana, q1, true, 1000);
		responder(ana, q1, false, 3000);
		responderEnBlanco(ana, q2);

		estadisticas(ana, "/resumen?oposicionId=" + opo)
				.andExpect(jsonPath("$.cifras.respuestas").value(3))
				.andExpect(jsonPath("$.cifras.aciertos").value(1))
				.andExpect(jsonPath("$.cifras.fallos").value(1))
				.andExpect(jsonPath("$.cifras.blancos").value(1))
				.andExpect(jsonPath("$.cifras.porcentajeAcierto").value(33.3))
				.andExpect(jsonPath("$.cifras.tiempoMedioMs").value(2000))
				.andExpect(jsonPath("$.preguntasDistintas").value(2));

		estadisticas(ana, "/categorias?oposicionId=" + opo)
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id").value(categoria))
				.andExpect(jsonPath("$[0].cifras.respuestas").value(2))
				.andExpect(jsonPath("$[0].cifras.porcentajeAcierto").value(50.0))
				.andExpect(jsonPath("$[0].media").value(nullValue()));

		estadisticas(ana, "/temas?oposicionId=" + opo)
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].nombre").value("Tema A"))
				.andExpect(jsonPath("$[0].oposicionId").value(opo))
				.andExpect(jsonPath("$[0].cifras.respuestas").value(2))
				.andExpect(jsonPath("$[1].nombre").value("Tema B"))
				.andExpect(jsonPath("$[1].cifras.respuestas").value(3))
				.andExpect(jsonPath("$[1].cifras.blancos").value(1));

		estadisticas(ana, "/oposiciones")
				.andExpect(jsonPath("$[?(@.id == " + opo + ")].cifras.respuestas", contains(3)));

		// Filtrar por otra oposición deja fuera estas respuestas
		estadisticas(ana, "/categorias?oposicionId=" + otraOpo).andExpect(jsonPath("$", hasSize(0)));
		estadisticas(ana, "/resumen?oposicionId=" + otraOpo)
				.andExpect(jsonPath("$.cifras.respuestas").value(0))
				.andExpect(jsonPath("$.cifras.porcentajeAcierto").value(nullValue()));
	}

	@Test
	void cada_usuario_ve_solo_lo_suyo_y_la_media_exige_varios_usuarios() throws Exception {
		Sesion bea = iniciarSesion("bea-" + sufijo, CodigoRol.OPOSITOR);
		Sesion carlos = iniciarSesion("carlos-" + sufijo, CodigoRol.OPOSITOR);
		responder(ana, q1, true, null);
		responder(ana, q1, false, null);
		responder(bea, q1, true, null);

		estadisticas(bea, "/categorias?oposicionId=" + opo)
				.andExpect(jsonPath("$[0].cifras.respuestas").value(1))
				.andExpect(jsonPath("$[0].cifras.porcentajeAcierto").value(100.0))
				.andExpect(jsonPath("$[0].cifras.tiempoMedioMs").value(nullValue()))
				// Solo 2 usuarios: no se muestra la media
				.andExpect(jsonPath("$[0].media").value(nullValue()));

		responder(carlos, q1, true, null);
		// 3 usuarios, 3 aciertos de 4 respuestas
		estadisticas(ana, "/categorias?oposicionId=" + opo)
				.andExpect(jsonPath("$[0].cifras.respuestas").value(2))
				.andExpect(jsonPath("$[0].media.porcentajeAcierto").value(75.0))
				.andExpect(jsonPath("$[0].media.usuarios").value(3));

		// Un usuario sin respuestas no ve nada
		Sesion nuevo = iniciarSesion("nuevo-" + sufijo, CodigoRol.OPOSITOR);
		estadisticas(nuevo, "/temas").andExpect(jsonPath("$", hasSize(0)));
		estadisticas(nuevo, "/resumen").andExpect(jsonPath("$.cifras.respuestas").value(0));
	}

	@Test
	void evolucion_en_la_zona_horaria_del_usuario() throws Exception {
		responder(ana, q1, true, null);
		responder(ana, q2, false, null);
		responder(ana, q2, true, null);
		// 23:30 UTC del 28 de marzo de 2026 es ya 29 en Madrid; ese día cambia la hora
		fijarFechas("2026-03-28 23:30:00", "2026-03-30 10:00:00", "2026-03-30 23:59:00");

		String rango = "&desde=2026-03-27T00:00:00Z&hasta=2026-03-31T00:00:00Z";
		estadisticas(ana, "/evolucion?agrupacion=DIA&zona=Europe/Madrid" + rango)
				.andExpect(jsonPath("$.zona").value("Europe/Madrid"))
				// 27 (desde) a 31 (las 00:00 UTC del 31 ya son las 02:00 en Madrid)
				.andExpect(jsonPath("$.puntos", hasSize(5)))
				.andExpect(jsonPath("$.puntos[0].inicio").value("2026-03-27"))
				.andExpect(jsonPath("$.puntos[1].cifras.respuestas").value(0))
				.andExpect(jsonPath("$.puntos[2].inicio").value("2026-03-29"))
				.andExpect(jsonPath("$.puntos[2].cifras.respuestas").value(1))
				.andExpect(jsonPath("$.puntos[3].cifras.respuestas").value(1))
				.andExpect(jsonPath("$.puntos[4].cifras.respuestas").value(1));

		estadisticas(ana, "/evolucion?agrupacion=DIA&zona=UTC" + rango)
				.andExpect(jsonPath("$.puntos", hasSize(4)))
				.andExpect(jsonPath("$.puntos[1].inicio").value("2026-03-28"))
				.andExpect(jsonPath("$.puntos[1].cifras.respuestas").value(1))
				.andExpect(jsonPath("$.puntos[3].cifras.respuestas").value(2))
				.andExpect(jsonPath("$.puntos[3].cifras.porcentajeAcierto").value(50.0));

		// Semanas que empiezan en lunes: 23 de marzo y 30 de marzo
		estadisticas(ana, "/evolucion?agrupacion=SEMANA&zona=Europe/Madrid" + rango)
				.andExpect(jsonPath("$.puntos", hasSize(2)))
				.andExpect(jsonPath("$.puntos[0].inicio").value("2026-03-23"))
				.andExpect(jsonPath("$.puntos[0].cifras.respuestas").value(1))
				.andExpect(jsonPath("$.puntos[1].inicio").value("2026-03-30"))
				.andExpect(jsonPath("$.puntos[1].cifras.respuestas").value(2));

		// Sin rango: desde la primera respuesta
		estadisticas(ana, "/evolucion?agrupacion=MES&zona=UTC&hasta=2026-04-01T00:00:00Z")
				.andExpect(jsonPath("$.puntos", hasSize(1)))
				.andExpect(jsonPath("$.puntos[0].inicio").value("2026-03-01"))
				.andExpect(jsonPath("$.puntos[0].cifras.respuestas").value(3));
	}

	@Test
	void errores_y_permisos() throws Exception {
		mvc.perform(get("/api/v1/estadisticas/resumen")).andExpect(status().isUnauthorized());
		estadisticas(ana, "/resumen?desde=2026-02-01T00:00:00Z&hasta=2026-01-01T00:00:00Z")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("rango-fechas-invalido"));
		estadisticas(ana, "/evolucion?zona=Marte/Olympus")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("zona-horaria-desconocida"));
		estadisticas(ana, "/evolucion?agrupacion=DIA&desde=2020-01-01T00:00:00Z&hasta=2026-01-01T00:00:00Z")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("rango-demasiado-amplio"));
		estadisticas(ana, "/evolucion?agrupacion=MES&zona=UTC&desde=2020-01-01T00:00:00Z&hasta=2026-01-01T00:00:00Z")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.puntos", hasSize(72)));
		estadisticas(ana, "/evolucion?agrupacion=ANIO").andExpect(status().isBadRequest());
	}

	private void fijarFechas(String... fechas) {
		var ids = jdbc.sql("SELECT id FROM respuesta_usuario WHERE usuario_id = ? ORDER BY id").param(ana.usuarioId())
				.query(Long.class).list();
		for (int i = 0; i < fechas.length; i++) {
			jdbc.sql("UPDATE respuesta_usuario SET fecha = ? WHERE id = ?").params(fechas[i], ids.get(i)).update();
		}
	}

	private void responder(Sesion s, long pregunta, boolean acertar, Integer tiempoMs) throws Exception {
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta)
				.query(Long.class).single();
		long opcion = jdbc.sql("SELECT id FROM opcion_respuesta WHERE pregunta_version_id = ? AND es_correcta = ?"
				+ " ORDER BY orden LIMIT 1").params(version, acertar).query(Long.class).single();
		corregir(s, pregunta, version, opcion, tiempoMs);
	}

	private void responderEnBlanco(Sesion s, long pregunta) throws Exception {
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta)
				.query(Long.class).single();
		corregir(s, pregunta, version, null, null);
	}

	private void corregir(Sesion s, long pregunta, long version, Long opcion, Integer tiempoMs) throws Exception {
		mvc.perform(post("/api/v1/preguntas/{id}/corregir", pregunta).header(HttpHeaders.AUTHORIZATION, s.bearer())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"versionId\":" + version + ",\"opcionId\":" + opcion + ",\"tiempoMs\":" + tiempoMs + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.guardada").value(true));
	}

	private ResultActions estadisticas(Sesion s, String ruta) throws Exception {
		return mvc.perform(get("/api/v1/estadisticas" + ruta).header(HttpHeaders.AUTHORIZATION, s.bearer()));
	}

	private long pregunta(String enunciado, String temas, String categorias) throws Exception {
		return crear("/api/v1/preguntas", """
				{"enunciado":"%s","temaIds":%s,"categoriaIds":%s,"publicar":true,
				 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"},{"texto":"Quizá"}]}"""
				.formatted(enunciado, temas, categorias));
	}

	private long crear(String ruta, String json) throws Exception {
		String r = mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(r, "$.id")).longValue();
	}
}
