package es.oposiciones.catalogo;

/**
 * Roles conocidos por el código, con el id sembrado en {@code cat_rol}.
 * El nombre del enum coincide con {@code cat_rol.codigo} y con la autoridad {@code ROLE_<codigo>}.
 */
public enum CodigoRol {
	/** Opositor: practica, guarda estadísticas y crea preguntas propias. */
	OPOSITOR(1L),
	/** Empresa (academia o preparador). */
	EMPRESA(2L),
	/** Administrador de la plataforma; solo se crea desde el backend. */
	ADMINISTRADOR(3L);

	private final long id;

	CodigoRol(long id) {
		this.id = id;
	}

	/**
	 * @return id en {@code cat_rol}
	 */
	public long id() {
		return id;
	}
}
