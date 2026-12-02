package es.oposiciones.privacidad;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;

/**
 * Derecho de supresión (plan §6): la cuenta pasa a anonimizada.
 *
 * <ul>
 * <li>Se borran los datos personales de uso (tokens, repaso, marcadores, notas, preferencias,
 * medallas) y la pertenencia a grupos y empresas (las empresas dejan de ver sus
 * resultados).</li>
 * <li>Se rompe el vínculo con sus respuestas, exámenes, reportes, importaciones, preguntas y
 * plantillas, que pasan al usuario genérico {@value #USUARIO_ELIMINADO}: las estadísticas
 * agregadas y las preguntas públicas se conservan.</li>
 * <li>En todas las tablas de auditoría (columnas de autoría y {@code revision_auditoria}) se
 * sustituye al usuario por el genérico y se borra la IP; el historial del propio usuario
 * pierde nick, email, alias y {@code chat_id}. La traza se conserva sin datos identificables.</li>
 * </ul>
 *
 * <p>No se permite a administradores ni a propietarios de una empresa (antes hay que darla de
 * baja). Todo ocurre en una transacción.</p>
 */
@Service
public class ServicioBajaCuenta {

	/** Usuario genérico sembrado en V2 («usuario-eliminado»). */
	static final long USUARIO_ELIMINADO = 2;

	/** Datos personales de uso que se borran. */
	private static final List<String> BORRAR = List.of("token_acceso", "token_refresco", "repaso_pregunta",
			"pregunta_marcada", "nota_pregunta", "preferencia_progreso", "medalla_usuario", "grupo_miembro",
			"invitacion_grupo", "empresa_usuario", "mensaje_contacto", "usuario_oposicion", "plan_estudio", "preferencia_aviso", "aviso_enviado", "pregunta_bot", "preferencia_repaso", "motivo_fallo", "sesion_estudio", "filtro_practica");

	/** Registros que se conservan desvinculados (tabla y columna del usuario). */
	private static final List<String[]> DESVINCULAR = List.of(new String[] { "respuesta_usuario", "usuario_id" },
			new String[] { "intento_examen", "usuario_id" }, new String[] { "importacion_lote", "usuario_id" },
			new String[] { "pregunta", "autor_id" }, new String[] { "plantilla_examen", "autor_id" },
			new String[] { "mensaje_contacto", "atendido_por" });

	private final JdbcClient jdbc;
	private final ServicioUsuario usuarios;
	private final TransactionTemplate nueva;

	/**
	 * @param jdbc       sentencias sobre las tablas de cada módulo
	 * @param usuarios   anonimización de la fila del usuario
	 * @param transacciones para limpiar, tras confirmar, la revisión que Envers escribe al final
	 */
	public ServicioBajaCuenta(JdbcClient jdbc, ServicioUsuario usuarios, PlatformTransactionManager transacciones) {
		this.jdbc = jdbc;
		this.usuarios = usuarios;
		this.nueva = new TransactionTemplate(transacciones);
		this.nueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/**
	 * @param confirmacion nick del usuario, escrito por él para confirmar
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void darDeBaja(String confirmacion) {
		long u = UsuarioActual.id();
		Usuario usuario = usuarios.obtener(u);
		if (!usuario.getNick().equals(confirmacion == null ? null : confirmacion.strip())) {
			throw ErrorNegocio.reglaIncumplida("confirmacion-incorrecta", "Escribe tu nick exactamente para confirmar.");
		}
		if (usuario.codigosRol().contains("ADMINISTRADOR")) {
			throw ErrorNegocio.reglaIncumplida("baja-administrador",
					"Una cuenta de administración no se borra desde aquí: pídeselo a otro administrador.");
		}
		boolean propietario = jdbc.sql("""
				SELECT COUNT(*) FROM empresa_usuario eu JOIN empresa e ON e.id = eu.empresa_id AND e.eliminado = 0
				 WHERE eu.usuario_id = ? AND eu.rol_id = 1""").param(u).query(Long.class).single() > 0;
		if (propietario) {
			throw ErrorNegocio.reglaIncumplida("baja-propietario-empresa",
					"Eres propietario de una empresa. Escríbenos para darla de baja o traspasarla antes de borrar tu cuenta.");
		}

		// 1. La fila del usuario queda anónima (con su revisión de auditoría)
		String anonimo = usuarios.anonimizar(u);

		// 2. Datos personales de uso
		BORRAR.forEach(tabla -> jdbc.sql("DELETE FROM " + tabla + " WHERE usuario_id = ?").param(u).update());

		// 3. Registros que se conservan, sin vínculo con la persona
		DESVINCULAR.forEach(t -> jdbc.sql("UPDATE " + t[0] + " SET " + t[1] + " = ? WHERE " + t[1] + " = ?")
				.params(USUARIO_ELIMINADO, u).update());
		// Un reporte por usuario y pregunta: si el genérico ya tiene uno, el del usuario se queda en su fila anónima
		jdbc.sql("UPDATE IGNORE reporte_pregunta SET usuario_id = ? WHERE usuario_id = ?").params(USUARIO_ELIMINADO, u).update();

		// 4. Auditoría: autoría en todas las tablas (también las _aud) y cabeceras de revisión
		List<Map<String, Object>> columnas = jdbc.sql("""
				SELECT TABLE_NAME AS tabla, COLUMN_NAME AS columna FROM information_schema.COLUMNS
				 WHERE TABLE_SCHEMA = DATABASE()
				   AND (COLUMN_NAME IN ('creado_por', 'modificado_por', 'autor_id')
				        OR (COLUMN_NAME = 'usuario_id' AND TABLE_NAME LIKE '%\\_aud'))""").query().listOfRows();
		for (Map<String, Object> c : columnas) {
			String tabla = (String) c.get("tabla");
			String columna = (String) c.get("columna");
			jdbc.sql("UPDATE `" + tabla + "` SET `" + columna + "` = ? WHERE `" + columna + "` = ?")
					.params(USUARIO_ELIMINADO, u).update();
		}
		limpiarRevisiones(u);
		// Envers escribe la revisión de la anonimización al confirmar: se limpia justo después
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				nueva.executeWithoutResult(estado -> limpiarRevisiones(u));
			}
		});
		jdbc.sql("""
				UPDATE usuario_aud SET nick = ?, email = NULL, alias_telegram = NULL, telegram_chat_id = NULL
				 WHERE id = ?""").params(anonimo, u).update();
	}

	private void limpiarRevisiones(long u) {
		jdbc.sql("UPDATE revision_auditoria SET usuario_id = ?, ip = NULL WHERE usuario_id = ?").params(USUARIO_ELIMINADO, u).update();
	}
}
