package es.oposiciones.estudio;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.pregunta.PracticaDtos.PeticionAleatoria;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.json.JsonMapper;

/**
 * Filtros de práctica con nombre: el usuario guarda una combinación (oposición, temas, norma y artículos,
 * solo nuevas…) para volver a ella con un clic desde cualquier dispositivo. Datos personales con SQL, sin
 * Envers; se exportan y se borran con la cuenta.
 */
@Service
public class ServicioFiltrosPractica {

	/** Filtros guardados por usuario, como mucho. */
	static final int MAXIMO = 20;

	/**
	 * @param nombre  nombre del filtro (único por usuario)
	 * @param filtros filtros del sorteo (sin preguntas excluidas)
	 */
	public record PeticionFiltro(@NotBlank @Size(max = 80) String nombre, @NotNull @Valid PeticionAleatoria filtros) {
	}

	/**
	 * @param id      filtro
	 * @param nombre  nombre
	 * @param filtros filtros del sorteo
	 * @param fecha   cuándo se guardó
	 */
	public record FiltroPractica(long id, String nombre, PeticionAleatoria filtros, Instant fecha) {
	}

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final Clock reloj;

	/**
	 * @param jdbc  sentencias
	 * @param json  serialización de los filtros
	 * @param reloj reloj UTC
	 */
	public ServicioFiltrosPractica(JdbcClient jdbc, JsonMapper json, Clock reloj) {
		this.jdbc = jdbc;
		this.json = json;
		this.reloj = reloj;
	}

	/**
	 * @return filtros del usuario, por nombre
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<FiltroPractica> mios() {
		return jdbc.sql("SELECT id, nombre, filtros, fecha FROM filtro_practica WHERE usuario_id = ? ORDER BY nombre")
				.param(UsuarioActual.id())
				.query((rs, i) -> new FiltroPractica(rs.getLong(1), rs.getString(2),
						json.readValue(rs.getString(3), PeticionAleatoria.class),
						rs.getObject(4, LocalDateTime.class).toInstant(ZoneOffset.UTC)))
				.list();
	}

	/**
	 * Guarda un filtro; si ya hay uno con ese nombre, lo sustituye.
	 *
	 * @param p nombre y filtros
	 * @return filtro guardado
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public FiltroPractica guardar(PeticionFiltro p) {
		long usuario = UsuarioActual.id();
		String nombre = TextoSeguro.exigir(p.nombre().strip(), "nombre");
		PeticionAleatoria f = p.filtros();
		// Las preguntas excluidas son de una sesión concreta: no se guardan
		PeticionAleatoria sinExcluir = new PeticionAleatoria(f.categoriaIds(), f.temaIds(), f.oposicionId(),
				f.incluirDesarrollo(), null, f.grupoId(), f.soloNuevas(), f.normaId(), f.articuloDesde(), f.articuloHasta());
		String texto = json.writeValueAsString(sinExcluir);
		LocalDateTime ahora = LocalDateTime.ofInstant(reloj.instant(), ZoneOffset.UTC);
		int cambiadas = jdbc.sql("UPDATE filtro_practica SET filtros = ?, fecha = ? WHERE usuario_id = ? AND nombre = ?")
				.params(texto, ahora, usuario, nombre).update();
		if (cambiadas == 0) {
			long cuantos = jdbc.sql("SELECT COUNT(*) FROM filtro_practica WHERE usuario_id = ?").param(usuario)
					.query(Long.class).single();
			if (cuantos >= MAXIMO) {
				throw ErrorNegocio.reglaIncumplida("demasiados-filtros",
						"Puedes guardar como mucho " + MAXIMO + " filtros: borra alguno antes.");
			}
			try {
				jdbc.sql("INSERT INTO filtro_practica (usuario_id, nombre, filtros, fecha) VALUES (?, ?, ?, ?)")
						.params(usuario, nombre, texto, ahora).update(new GeneratedKeyHolder());
			} catch (DuplicateKeyException e) {
				throw ErrorNegocio.reglaIncumplida("filtro-duplicado", "Ya tienes un filtro con ese nombre.");
			}
		}
		return mios().stream().filter(x -> x.nombre().equals(nombre)).findFirst().orElseThrow();
	}

	/**
	 * @param id filtro propio (si no, 404)
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void borrar(long id) {
		if (jdbc.sql("DELETE FROM filtro_practica WHERE id = ? AND usuario_id = ?").params(id, UsuarioActual.id()).update() == 0) {
			throw ErrorNegocio.noEncontrado("filtro de práctica", id);
		}
	}
}
