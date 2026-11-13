package es.oposiciones.empresa;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO de la API de grupos e invitaciones.
 */
public final class GrupoDtos {

	private GrupoDtos() {
	}

	/**
	 * Alta o modificación de un grupo.
	 *
	 * @param titulo      nombre del grupo
	 * @param oposicionId oposición que prepara (opcional)
	 * @param descripcion descripción opcional
	 * @param activo      si admite invitaciones (por defecto sí)
	 * @param version     versión leída (obligatoria al modificar)
	 * @param ranking     si los alumnos ven la clasificación del grupo (por defecto no)
	 */
	public record PeticionGrupo(
			@NotBlank @Size(max = 200) String titulo,
			Long oposicionId,
			@Size(max = 2000) String descripcion,
			Boolean activo,
			Long version,
			Boolean ranking) {
	}

	/**
	 * Grupo visto por la empresa.
	 *
	 * @param id                     id
	 * @param empresaId              empresa
	 * @param titulo                 nombre
	 * @param oposicionId            oposición (puede ser null)
	 * @param oposicionTitulo        título de la oposición
	 * @param descripcion            descripción
	 * @param activo                 si admite invitaciones
	 * @param miembros               número de alumnos
	 * @param invitacionesPendientes invitaciones sin responder
	 * @param version                versión para concurrencia optimista
	 * @param ranking                si los alumnos ven la clasificación
	 * @param categoriaFavoritaIds   categorías favoritas del grupo
	 */
	public record GrupoDto(long id, long empresaId, String titulo, Long oposicionId, String oposicionTitulo,
			String descripcion, boolean activo, long miembros, long invitacionesPendientes, Long version, boolean ranking,
			java.util.Set<Long> categoriaFavoritaIds) {
	}

	/**
	 * @param categoriaIds categorías globales o de la empresa del grupo (vacío = ninguna)
	 */
	public record PeticionFavoritas(@jakarta.validation.constraints.NotNull @Size(max = 50) java.util.Set<Long> categoriaIds) {
	}

	/**
	 * @param id     categoría
	 * @param nombre nombre
	 */
	public record CategoriaFavorita(long id, String nombre) {
	}

	/**
	 * @param usuarioId opositor
	 * @param nick      nick
	 * @param desde     fecha de entrada en el grupo
	 */
	public record MiembroGrupoDto(long usuarioId, String nick, Instant desde) {
	}

	/**
	 * @param nick nick del opositor invitado
	 */
	public record PeticionInvitacion(@NotBlank @Size(max = 40) String nick) {
	}

	/**
	 * Invitación vista por la empresa (con el nick del invitado) o por el opositor (con la
	 * empresa y el grupo).
	 *
	 * @param id             id
	 * @param grupoId        grupo
	 * @param grupoTitulo    nombre del grupo
	 * @param empresaNombre  empresa que invita
	 * @param nick           opositor invitado
	 * @param estado         PENDIENTE, ACEPTADA, RECHAZADA o CANCELADA
	 * @param fechaCreacion  cuándo se envió
	 * @param fechaRespuesta cuándo se respondió o se canceló
	 */
	public record InvitacionDto(long id, long grupoId, String grupoTitulo, String empresaNombre, String nick, String estado,
			Instant fechaCreacion, Instant fechaRespuesta) {
	}

	/**
	 * Grupo visto por uno de sus alumnos: con qué empresa comparte sus resultados.
	 *
	 * @param grupoId         grupo
	 * @param titulo          nombre del grupo
	 * @param empresaNombre   empresa
	 * @param oposicionTitulo oposición que prepara
	 * @param desde           fecha de entrada
	 * @param ranking         si el grupo muestra la clasificación a sus alumnos
	 * @param favoritas       categorías favoritas del grupo (para practicarlas)
	 */
	public record MiGrupoDto(long grupoId, String titulo, String empresaNombre, String oposicionTitulo, Instant desde,
			boolean ranking, java.util.List<CategoriaFavorita> favoritas) {
	}
}
