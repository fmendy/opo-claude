package es.oposiciones.privacidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * RGPD (plan §6): aceptación versionada de la política, exportación de todos los datos y
 * baja de la cuenta, que la deja anonimizada sin datos identificables en la auditoría.
 */
class PrivacidadTest extends PruebaIntegracion {

	@org.springframework.beans.factory.annotation.Autowired
	private ServicioDatosPersonales datosPersonales;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void la_politica_se_acepta_una_vez_por_version() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion ana = iniciarSesion("rgpd-pol-" + s, CodigoRol.OPOSITOR);
		String version = JsonPath.read(mvc.perform(get("/api/v1/cuenta").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$.consentimientoPendiente").value(true))
				.andReturn().getResponse().getContentAsString(), "$.versionPolitica");
		enviar(post("/api/v1/cuenta/consentimiento"), ana.bearer(), "{\"version\":\"1999-01-01\"}")
				.andExpect(jsonPath("$.codigo").value("version-politica-obsoleta"));
		enviar(post("/api/v1/cuenta/consentimiento"), ana.bearer(), "{\"version\":\"" + version + "\"}")
				.andExpect(status().isNoContent());
		enviar(post("/api/v1/cuenta/consentimiento"), ana.bearer(), "{\"version\":\"" + version + "\"}")
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/cuenta").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$.consentimientoPendiente").value(false));
		assertThat(contar("SELECT COUNT(*) FROM consentimiento WHERE usuario_id = ?", ana.usuarioId())).isEqualTo(1);
	}

	@Test
	void exporta_todos_mis_datos_en_json_y_csv() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion ana = iniciarSesion("rgpd-exp-" + s, CodigoRol.OPOSITOR);
		long pregunta = preguntaPublica(s);
		responder(ana, pregunta);
		mvc.perform(put("/api/v1/preguntas/" + pregunta + "/marcador").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().is2xxSuccessful());

		mvc.perform(get("/api/v1/cuenta/exportacion").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString(".json")))
				.andExpect(jsonPath("$.cuenta[0].nick").value("rgpd-exp-" + s))
				.andExpect(jsonPath("$.respuestas.length()").value(1))
				.andExpect(jsonPath("$.respuestas[0].pregunta_id").value(pregunta))
				.andExpect(jsonPath("$.marcadores.length()").value(1))
				.andExpect(jsonPath("$.grupos.length()").value(0));
		byte[] zip = mvc.perform(get("/api/v1/cuenta/exportacion?formato=CSV").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		List<String> ficheros = new ArrayList<>();
		String respuestas = null;
		try (ZipInputStream entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
				ficheros.add(e.getName());
				String texto = new String(entrada.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
				if (e.getName().equals("respuestas.csv")) {
					respuestas = texto;
				}
				if (e.getName().equals("grupos.csv")) {
					// Apartado vacío: solo la cabecera
					assertThat(texto.strip()).isEqualTo("﻿grupo;empresa;desde");
				}
			}
		}
		assertThat(ficheros).contains("cuenta.csv", "respuestas.csv", "marcadores.csv", "grupos.csv");
		assertThat(respuestas).contains("pregunta_id").contains(String.valueOf(pregunta));
		// Con visor: ZIP con los datos y una página que los muestra sin conexión
		for (String formato : List.of("JSON", "CSV")) {
			byte[] conVisor = mvc.perform(get("/api/v1/cuenta/exportacion").param("formato", formato).param("visor", "true")
					.header(HttpHeaders.AUTHORIZATION, ana.bearer())).andExpect(status().isOk())
					.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString(".zip")))
					.andReturn().getResponse().getContentAsByteArray();
			java.util.Map<String, String> entradas = new java.util.LinkedHashMap<>();
			try (ZipInputStream entrada = new ZipInputStream(new ByteArrayInputStream(conVisor))) {
				for (ZipEntry e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
					entradas.put(e.getName(), new String(entrada.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
				}
			}
			assertThat(entradas).containsKey("index.html").containsKey(formato.equals("JSON") ? "mis-datos.json" : "respuestas.csv");
			assertThat(entradas.get("index.html")).contains("rgpd-exp-" + s).doesNotContain("/*DATOS*/");
		}
		mvc.perform(get("/api/v1/cuenta/exportacion")).andExpect(status().isUnauthorized());
	}

	@Test
	void el_visor_no_deja_que_un_texto_cierre_el_bloque_de_datos() {
		String html = datosPersonales.visor(java.util.Map.of("notas",
				List.of(java.util.Map.of("texto", "</script><img src=x onerror=alert(1)>"))));
		String escapado = "\\" + "u003c"; // la secuencia escapada, no el carácter
		assertThat(html).doesNotContain("</script><img").contains(escapado + "/script>" + escapado + "img");
		assertThat(html.indexOf("</script>")).isGreaterThan(html.indexOf(escapado + "img"));
	}

	@Test
	void la_baja_anonimiza_la_cuenta_y_borra_los_datos_identificables() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("rgpd-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion propietario = iniciarSesion("rgpd-prop-" + s, CodigoRol.OPOSITOR);
		Sesion ana = iniciarSesion("rgpd-baja-" + s, CodigoRol.OPOSITOR);
		long pregunta = preguntaPublica(s);
		responder(ana, pregunta);
		// Ana deja rastro en la auditoría: crea una pregunta propia
		enviar(post("/api/v1/preguntas"), ana.bearer(), "{\"enunciado\":\"Pregunta de quien se da de baja " + s
				+ "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},{\"texto\":\"No\"}],\"publicar\":true}")
				.andExpect(status().isCreated());
		// Y está en el grupo de una empresa
		String json = enviar(post("/api/v1/empresas"), propietario.bearer(), "{\"nombre\":\"Rgpd " + s
				+ "\",\"identificadorFiscal\":\"" + dniAleatorio() + "\"}").andReturn().getResponse().getContentAsString();
		long empresa = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/admin/empresas/" + empresa + "/verificar"), admin, "").andExpect(status().isOk());
		json = enviar(post("/api/v1/empresas/" + empresa + "/grupos"), propietario.bearer(), "{\"titulo\":\"G\"}")
				.andReturn().getResponse().getContentAsString();
		long grupo = ((Number) JsonPath.read(json, "$.id")).longValue();
		json = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), propietario.bearer(), "{\"nick\":\"rgpd-baja-" + s + "\"}")
				.andReturn().getResponse().getContentAsString();
		enviar(post("/api/v1/invitaciones/" + JsonPath.read(json, "$.id") + "/aceptar"), ana.bearer(), "").andExpect(status().isOk());

		// Ni el propietario de una empresa ni un administrador se dan de baja aquí; hay que confirmar con el nick
		enviar(delete("/api/v1/cuenta"), propietario.bearer(), "{\"confirmacion\":\"rgpd-prop-" + s + "\"}")
				.andExpect(jsonPath("$.codigo").value("baja-propietario-empresa"));
		enviar(delete("/api/v1/cuenta"), admin, "{\"confirmacion\":\"rgpd-admin-" + s + "\"}")
				.andExpect(jsonPath("$.codigo").value("baja-administrador"));
		enviar(delete("/api/v1/cuenta"), ana.bearer(), "{\"confirmacion\":\"otro\"}")
				.andExpect(jsonPath("$.codigo").value("confirmacion-incorrecta"));

		enviar(delete("/api/v1/cuenta"), ana.bearer(), "{\"confirmacion\":\"rgpd-baja-" + s + "\"}")
				.andExpect(status().isNoContent());

		long u = ana.usuarioId();
		assertThat(jdbc.sql("SELECT nick FROM usuario WHERE id = ?").param(u).query(String.class).single()).isEqualTo("anonimo-" + u);
		assertThat(contar("SELECT estado_id FROM usuario WHERE id = ?", u)).isEqualTo(3);
		assertThat(contar("SELECT COUNT(*) FROM usuario_rol WHERE usuario_id = ?", u)).isZero();
		// Sin vínculo con sus respuestas, preguntas ni grupos; sin sesiones
		assertThat(contar("SELECT COUNT(*) FROM respuesta_usuario WHERE usuario_id = ?", u)).isZero();
		assertThat(contar("SELECT COUNT(*) FROM pregunta WHERE autor_id = ?", u)).isZero();
		assertThat(contar("SELECT COUNT(*) FROM grupo_miembro WHERE usuario_id = ?", u)).isZero();
		assertThat(contar("SELECT COUNT(*) FROM token_refresco WHERE usuario_id = ?", u)).isZero();
		// Auditoría sin datos identificables
		assertThat(contar("SELECT COUNT(*) FROM usuario_aud WHERE nick = ?", "rgpd-baja-" + s)).isZero();
		assertThat(contar("SELECT COUNT(*) FROM revision_auditoria WHERE usuario_id = ?", u)).isZero();
		assertThat(contar("SELECT COUNT(*) FROM pregunta_aud WHERE autor_id = ? OR creado_por = ?", u, u)).isZero();
		assertThat(contar("SELECT COUNT(*) FROM grupo_miembro_aud WHERE usuario_id = ?", u)).isZero();
		// Las estadísticas agregadas se conservan con el usuario genérico
		assertThat(contar("SELECT COUNT(*) FROM respuesta_usuario r JOIN pregunta_version v ON v.id = r.pregunta_version_id"
				+ " WHERE r.usuario_id = 2 AND v.pregunta_id = ?", pregunta)).isEqualTo(1);
		// No puede volver a entrar con su sesión
		mvc.perform(post("/api/v1/auth/refrescar").contentType(MediaType.APPLICATION_JSON)
				.content("{\"tokenRefresco\":\"" + ana.tokenRefresco() + "\"}"))
				.andExpect(status().isUnauthorized());
	}

	private long preguntaPublica(String s) throws Exception {
		Sesion autor = iniciarSesion("rgpd-autor-" + s, CodigoRol.OPOSITOR);
		String json = enviar(post("/api/v1/preguntas"), autor.bearer(), "{\"enunciado\":\"Pregunta pública para RGPD " + s
				+ "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},{\"texto\":\"No\"}],\"publicar\":true}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}

	private void responder(Sesion s, long pregunta) throws Exception {
		long version = contar("SELECT version_actual_id FROM pregunta WHERE id = ?", pregunta);
		enviar(post("/api/v1/preguntas/" + pregunta + "/corregir"), s.bearer(), "{\"versionId\":" + version + "}")
				.andExpect(status().isOk());
	}

	private long contar(String sql, Object... parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).single();
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String bearer, String cuerpo) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
				.content(cuerpo));
	}

	private static String dniAleatorio() {
		int numero = java.util.concurrent.ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
		return numero + String.valueOf("TRWAGMYFPDXBNJZSQVHLCKE".charAt(numero % 23));
	}
}
