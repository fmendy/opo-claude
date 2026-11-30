package es.oposiciones.importacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Importación de preguntas por CSV (plan §7.7): plantilla, validación por fila y columna,
 * duplicados, confirmación con auditoría IMPORTACION, informe de errores y la carga de
 * 1000 preguntas del criterio de terminado de la fase 1.
 */
class ImportacionTest extends PruebaIntegracion {

	private static final String CABECERA = "tipo;enunciado;opcion_1;opcion_2;opcion_3;opcion_4;correcta;explicacion;"
			+ "categorias;temas;origen;detalle_origen;norma;articulo";

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private ServicioImportacion importaciones;

	private String s;
	private Sesion admin;
	private Sesion opositor;
	private long tema;
	private long categoria;
	private long norma;
	private long existente;

	@BeforeEach
	void preparar() throws Exception {
		String n = String.valueOf(System.nanoTime());
		s = n.substring(n.length() - 9);
		admin = iniciarSesion("admin-importacion", CodigoRol.ADMINISTRADOR);
		opositor = iniciarSesion("importador-" + s, CodigoRol.OPOSITOR);
		long opo = crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Importacion " + s + "\",\"nivel\":\"C1\"}");
		tema = crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Constitucion " + s + "\"}");
		categoria = crear(admin, "/api/v1/admin/categorias", "{\"nombre\":\"Importadas " + s + "\"}");
		norma = crear(admin, "/api/v1/admin/normas", "{\"titulo\":\"Constitución Española " + s + "\"}");
		existente = crear(admin, "/api/v1/preguntas", """
				{"enunciado":"Cual es el organo que ejerce la potestad legislativa del Estado espanol %s","temaIds":[%d],
				 "publicar":true,"opciones":[{"texto":"Las Cortes Generales","correcta":true},{"texto":"El Gobierno"}]}"""
				.formatted(s, tema));
	}

	@Test
	void valida_cada_fila_y_crea_solo_las_correctas() throws Exception {
		String csv = String.join("\n", CABECERA,
				// 2: correcta, con todo
				"TEST;La capital de España según la Constitución %S es:;Madrid;Toledo;Sevilla;;1;Art. 5 CE;%C;%T;OFICIAL;Examen 2024;%N;5",
				// 3: desarrollo
				"DESARROLLO;Desarrolla el Título Preliminar %S;;;;;;Guion;;%T;;;;",
				// 4: correcta fuera de rango
				"TEST;Pregunta con la correcta mal %S;A;B;C;;5;;;%T;;;;",
				// 5: tema inexistente
				"TEST;Pregunta con un tema que no existe %S;A;B;;;1;;;999999999;;;;",
				// 6: HTML en una opción
				"TEST;Pregunta con HTML en una opción %S;A;<b>B</b>;;;1;;;%T;;;;",
				// 7: repite la fila 2
				"TEST;La capital de España según la Constitución %S es:;Madrid;Toledo;Sevilla;;1;;;%T;;;;",
				// 8: idéntica a una existente
				"TEST;Cual es el organo que ejerce la potestad legislativa del Estado espanol %S;Las Cortes Generales;El Gobierno;;;1;;;%T;;;;",
				// 9: texto entre comillas con ; y salto de línea
				"TEST;\"Completa: «A; B»\ny salto de línea %S\";Uno;Dos;;;2;;;%T;;;;",
				// 10: "ninguna de las anteriores" va siempre al final
				"TEST;¿Qué órgano aprueba los Presupuestos? %S;Las Cortes;El Rey;Ninguna de las anteriores;;1;;;%T;;;;",
				// 11: hueco entre opciones
				"TEST;Pregunta con un hueco en las opciones %S;A;;C;;1;;;%T;;;;",
				// 12: parecida a una existente (solo aviso)
				"TEST;¿Cual es el organo que ejerce la potestad legislativa del Estado %S?;Las Cortes;El Senado;;;1;;;%T;;;;")
				.replace("%S", s).replace("%C", String.valueOf(categoria)).replace("%T", String.valueOf(tema))
				.replace("%N", String.valueOf(norma));

		String json = subir(opositor, "preguntas.csv", csv.getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lote.estado").value("VALIDADA"))
				.andExpect(jsonPath("$.lote.filasTotales").value(11))
				.andExpect(jsonPath("$.lote.filasCorrectas").value(5))
				.andExpect(jsonPath("$.lote.filasErroneas").value(6))
				.andReturn().getResponse().getContentAsString();
		long lote = ((Number) JsonPath.read(json, "$.lote.id")).longValue();
		assertThat(columna(json, 4)).isEqualTo("correcta");
		assertThat(columna(json, 5)).isEqualTo("temas");
		assertThat(columna(json, 6)).isEqualTo("opcion_2");
		assertThat(mensaje(json, 7)).contains("Repite la fila 2");
		assertThat(mensaje(json, 8)).contains("idéntica (id " + existente + ")");
		assertThat(columna(json, 11)).isEqualTo("opcion_3");
		assertThat(JsonPath.<List<Boolean>>read(json, "$.incidencias[?(@.fila == 12)].bloqueante")).containsExactly(false);
		// Nada se ha creado todavía
		assertThat(preguntasDelImportador()).isZero();

		// Informe: solo las filas rechazadas, con sus valores y el motivo
		String informe = con(opositor, get("/api/v1/importaciones/{id}/errores.csv", lote)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		assertThat(informe).startsWith("﻿" + CABECERA + ";errores");
		assertThat(informe.lines().count()).isEqualTo(7);
		assertThat(informe).contains("correcta: La correcta debe ser un número entre 1 y 3").doesNotContain("Madrid;Toledo;Sevilla;;1;Art. 5 CE");

		// Otro usuario no ve el lote
		Sesion otro = iniciarSesion("curioso-" + s, CodigoRol.OPOSITOR);
		con(otro, get("/api/v1/importaciones/{id}", lote)).andExpect(status().isNotFound());

		con(opositor, post("/api/v1/importaciones/{id}/confirmar", lote))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.lote.estado").value("IMPORTANDO"));
		esperar(lote).andExpect(jsonPath("$.lote.filasImportadas").value(5))
				.andExpect(jsonPath("$.lote.filasCorrectas").value(5))
				.andExpect(jsonPath("$.incidencias[?(@.bloqueante == true)]", hasSize(6)));
		con(opositor, post("/api/v1/importaciones/{id}/confirmar", lote))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("importacion-ya-confirmada"));
		assertThat(preguntasDelImportador()).isEqualTo(5);

		// La fila 2 llega completa: activa, con categoría, tema, origen y fundamento
		long p = jdbc.sql("""
				SELECT p.id FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
				 WHERE p.autor_id = ? AND v.enunciado LIKE 'La capital%'""").param(opositor.usuarioId())
				.query(Long.class).single();
		con(opositor, get("/api/v1/preguntas/{id}", p))
				.andExpect(jsonPath("$.estado").value("ACTIVA"))
				.andExpect(jsonPath("$.origen").value("OFICIAL"))
				.andExpect(jsonPath("$.dificultad").value("MEDIA"))
				.andExpect(jsonPath("$.categorias[0].id").value(categoria))
				.andExpect(jsonPath("$.fundamentos[0].articulo").value("5"))
				.andExpect(jsonPath("$.opciones[0].correcta").value(true));
		// Auditoría con origen IMPORTACION y el importador como usuario
		Map<String, Object> revision = jdbc.sql("""
				SELECT r.usuario_id, r.origen_cambio_id, r.motivo FROM pregunta_aud a
				  JOIN revision_auditoria r ON r.id = a.revision_id WHERE a.id = ?""").param(p).query().singleRow();
		assertThat(((Number) revision.get("origen_cambio_id")).longValue()).isEqualTo(4L);
		assertThat(((Number) revision.get("usuario_id")).longValue()).isEqualTo(opositor.usuarioId());
		assertThat((String) revision.get("motivo")).isEqualTo("Importación " + lote + ", fila 2");
		// "Ninguna de las anteriores" queda con posición fija
		Boolean fija = jdbc.sql("""
				SELECT o.posicion_fija FROM opcion_respuesta o JOIN pregunta p ON p.version_actual_id = o.pregunta_version_id
				 WHERE p.autor_id = ? AND o.texto = 'Ninguna de las anteriores'""").param(opositor.usuarioId())
				.query(Boolean.class).single();
		assertThat(fija).isTrue();
		con(opositor, get("/api/v1/importaciones")).andExpect(jsonPath("$[0].id").value(lote));

		// Si el servidor se hubiera reiniciado a medias, al arrancar el lote se cierra con lo creado
		jdbc.sql("UPDATE importacion_lote SET estado_id = 2, filas_importadas = 0 WHERE id = ?").param(lote).update();
		importaciones.cerrarInterrumpidas();
		con(opositor, get("/api/v1/importaciones/{id}", lote))
				.andExpect(jsonPath("$.lote.estado").value("IMPORTADA"))
				.andExpect(jsonPath("$.lote.filasImportadas").value(5));
	}

	@Test
	void problemas_de_todo_el_fichero() throws Exception {
		// Separador , detectado y BOM de Excel
		String conComas = "﻿enunciado,opcion_1,opcion_2,correcta,temas\n"
				+ "\"Pregunta separada por comas, con coma %s\",Sí,No,1,%d\n".formatted(s, tema);
		subir(opositor, "comas.csv", conComas.getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.lote.filasCorrectas").value(1));

		subir(opositor, "latin1.csv", "enunciado;opcion_1\nPregunta con eñe;Sí".getBytes(StandardCharsets.ISO_8859_1))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("fichero-no-utf8"));
		subir(opositor, "raro.csv", "enunciado;respuesta\nUna pregunta larga;x".getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("columnas-desconocidas"));
		subir(opositor, "sin.csv", "tipo;opcion_1\nTEST;x".getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("falta-enunciado"));
		subir(opositor, "vacio.csv", (CABECERA + "\n").getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("sin-filas"));
		subir(opositor, "grande.csv", new byte[5 * 1024 * 1024 + 1]).andExpect(status().isPayloadTooLarge());

		mvc.perform(get("/api/v1/importaciones/plantilla-csv")).andExpect(status().isUnauthorized());
		String plantilla = con(opositor, get("/api/v1/importaciones/plantilla-csv")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		assertThat(plantilla).startsWith("﻿tipo;enunciado;opcion_1");
		// La plantilla se puede subir tal cual (sus ejemplos no usan ids)
		subir(opositor, "plantilla.csv", plantilla.getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.lote.filasCorrectas").value(2));
		String referencias = con(opositor, get("/api/v1/importaciones/referencias-csv"))
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		assertThat(referencias).contains("TEMA;" + tema + ";Constitucion " + s).contains("NORMA;" + norma + ";");
	}

	@Test
	void carga_1000_preguntas() throws Exception {
		StringBuilder csv = new StringBuilder(CABECERA);
		for (int i = 1; i <= 1000; i++) {
			csv.append("\nTEST;Pregunta masiva %d del lote %s: ¿cuánto suman %d y uno?;%d;%d;%d;;1;;%d;%d;PROPIA;;;"
					.formatted(i, s, i, i + 1, i + 2, i + 3, categoria, tema));
		}
		long inicio = System.nanoTime();
		String json = subir(opositor, "mil.csv", csv.toString().getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lote.filasCorrectas").value(1000))
				.andExpect(jsonPath("$.incidencias", hasSize(0)))
				.andReturn().getResponse().getContentAsString();
		long validacion = System.nanoTime();
		long lote = ((Number) JsonPath.read(json, "$.lote.id")).longValue();
		con(opositor, post("/api/v1/importaciones/{id}/confirmar", lote)).andExpect(status().isAccepted());
		esperar(lote).andExpect(jsonPath("$.lote.filasImportadas").value(1000));
		long fin = System.nanoTime();
		System.out.printf("Importación de 1000 preguntas: validación %d ms, confirmación %d ms%n",
				(validacion - inicio) / 1_000_000, (fin - validacion) / 1_000_000);
		assertThat(preguntasDelImportador()).isEqualTo(1000);
	}

	/** Consulta la importación hasta que termina (como mucho 3 minutos). */
	private ResultActions esperar(long lote) throws Exception {
		long limite = System.nanoTime() + 180_000_000_000L;
		while (System.nanoTime() < limite) {
			ResultActions r = con(opositor, get("/api/v1/importaciones/{id}", lote));
			if ("IMPORTADA".equals(JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.lote.estado"))) {
				return r;
			}
			Thread.sleep(200);
		}
		throw new AssertionError("La importación " + lote + " no ha terminado a tiempo");
	}

	private long preguntasDelImportador() {
		return jdbc.sql("SELECT COUNT(*) FROM pregunta WHERE autor_id = ?").param(opositor.usuarioId())
				.query(Long.class).single();
	}

	private static String columna(String json, int fila) {
		return JsonPath.<List<String>>read(json, "$.incidencias[?(@.fila == " + fila + ")].columna").getFirst();
	}

	private static String mensaje(String json, int fila) {
		return JsonPath.<List<String>>read(json, "$.incidencias[?(@.fila == " + fila + ")].mensaje").getFirst();
	}

	private ResultActions subir(Sesion sesion, String nombre, byte[] contenido) throws Exception {
		return mvc.perform(multipart("/api/v1/importaciones")
				.file(new MockMultipartFile("fichero", nombre, "text/csv", contenido))
				.header(HttpHeaders.AUTHORIZATION, sesion.bearer()));
	}

	private ResultActions con(Sesion sesion, MockHttpServletRequestBuilder peticion) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, sesion.bearer()));
	}

	private long crear(Sesion sesion, String ruta, String json) throws Exception {
		String r = con(sesion, post(ruta).contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(r, "$.id")).longValue();
	}
}
