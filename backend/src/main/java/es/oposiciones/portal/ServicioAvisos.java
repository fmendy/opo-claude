package es.oposiciones.portal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Avisos generales: la administración publica un texto entre dos fechas («Mantenimiento del
 * servidor el día X») y la web lo muestra a todos los visitantes, con o sin sesión, mientras está
 * vigente.
 */
@Service
public class ServicioAvisos {

	/** Situación de un aviso respecto al instante actual. */
	public enum EstadoAviso {
		/** Aún no ha empezado. */
		PROGRAMADO,
		/** Se está mostrando. */
		VIGENTE,
		/** Ya terminó. */
		CADUCADO
	}

	/**
	 * Aviso que ve cualquier visitante.
	 *
	 * @param id          id (la web recuerda los que el usuario ha cerrado)
	 * @param texto       texto
	 * @param importante  si se destaca
	 * @param fechaInicio desde cuándo se muestra
	 * @param fechaFin    hasta cuándo
	 * @param version     versión: si el aviso cambia, vuelve a mostrarse aunque se hubiera cerrado
	 */
	public record AvisoPublico(long id, String texto, boolean importante, Instant fechaInicio, Instant fechaFin,
			long version) {
	}

	/**
	 * Aviso visto por la administración.
	 *
	 * @param id          id
	 * @param texto       texto
	 * @param importante  si se destaca
	 * @param fechaInicio desde cuándo se muestra
	 * @param fechaFin    hasta cuándo
	 * @param estado      programado, vigente o caducado
	 * @param version     versión para concurrencia optimista
	 */
	public record AvisoAdminDto(long id, String texto, boolean importante, Instant fechaInicio, Instant fechaFin,
			EstadoAviso estado, long version) {
	}

	/**
	 * @param texto       texto (sin HTML)
	 * @param importante  si se destaca (por defecto no)
	 * @param fechaInicio desde cuándo se muestra
	 * @param fechaFin    hasta cuándo (posterior al inicio)
	 * @param version     versión leída (obligatoria al modificar)
	 */
	public record PeticionAviso(@NotBlank @Size(max = 500) String texto, Boolean importante,
			@NotNull Instant fechaInicio, @NotNull Instant fechaFin, Long version) {
	}

	private final AvisoGeneralRepositorio avisos;
	private final Clock reloj;

	/**
	 * @param avisos repositorio
	 * @param reloj  reloj UTC
	 */
	public ServicioAvisos(AvisoGeneralRepositorio avisos, Clock reloj) {
		this.avisos = avisos;
		this.reloj = reloj;
	}

	/**
	 * @return avisos vigentes ahora, los importantes primero
	 */
	@Transactional(readOnly = true)
	public List<AvisoPublico> vigentes() {
		Instant ahora = reloj.instant();
		return avisos.findByFechaInicioLessThanEqualAndFechaFinGreaterThanOrderByImportanteDescFechaInicioAscIdAsc(ahora, ahora)
				.stream()
				.map(a -> new AvisoPublico(a.getId(), a.getTexto(), a.isImportante(), a.getFechaInicio(), a.getFechaFin(),
						a.getVersion()))
				.toList();
	}

	/**
	 * @param pagina página (desde 0)
	 * @param tamano tamaño (1 a 100)
	 * @return todos los avisos, los más recientes primero
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<AvisoAdminDto> listar(int pagina, int tamano) {
		Instant ahora = reloj.instant();
		return Pagina.de(avisos.findAllByOrderByFechaInicioDescIdDesc(
				PageRequest.of(Math.max(0, pagina), Math.clamp(tamano, 1, 100))), a -> aDto(a, ahora));
	}

	/**
	 * @param p datos
	 * @return aviso creado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public AvisoAdminDto crear(PeticionAviso p) {
		AvisoGeneral a = new AvisoGeneral("", p.fechaInicio(), p.fechaFin());
		aplicar(a, p);
		return aDto(avisos.saveAndFlush(a), reloj.instant());
	}

	/**
	 * @param id aviso
	 * @param p  datos con la versión leída
	 * @return aviso modificado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public AvisoAdminDto modificar(long id, PeticionAviso p) {
		AvisoGeneral a = aviso(id);
		comprobarVersion(a, p.version());
		aplicar(a, p);
		return aDto(avisos.saveAndFlush(a), reloj.instant());
	}

	/**
	 * @param id      aviso
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		AvisoGeneral a = aviso(id);
		if (version != null) {
			comprobarVersion(a, version);
		}
		avisos.delete(a);
	}

	private void aplicar(AvisoGeneral a, PeticionAviso p) {
		if (!p.fechaFin().isAfter(p.fechaInicio())) {
			throw ErrorNegocio.reglaIncumplida("fechas-aviso", "La fecha de fin debe ser posterior a la de inicio.");
		}
		a.setTexto(TextoSeguro.exigir(p.texto(), "texto").strip());
		a.setImportante(Boolean.TRUE.equals(p.importante()));
		a.setFechaInicio(p.fechaInicio());
		a.setFechaFin(p.fechaFin());
	}

	private AvisoGeneral aviso(long id) {
		return avisos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("aviso", id));
	}

	private static void comprobarVersion(AvisoGeneral a, Long version) {
		if (version == null) {
			throw ErrorNegocio.reglaIncumplida("version-obligatoria",
					"Indica la versión que has leído para modificar el registro.");
		}
		if (!Objects.equals(a.getVersion(), version)) {
			throw ErrorNegocio.versionObsoleta();
		}
	}

	private static AvisoAdminDto aDto(AvisoGeneral a, Instant ahora) {
		EstadoAviso estado = ahora.isBefore(a.getFechaInicio()) ? EstadoAviso.PROGRAMADO
				: ahora.isBefore(a.getFechaFin()) ? EstadoAviso.VIGENTE : EstadoAviso.CADUCADO;
		return new AvisoAdminDto(a.getId(), a.getTexto(), a.isImportante(), a.getFechaInicio(), a.getFechaFin(), estado,
				a.getVersion());
	}
}
