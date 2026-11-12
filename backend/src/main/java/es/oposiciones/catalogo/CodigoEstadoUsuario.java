package es.oposiciones.catalogo;

/**
 * Estados de cuenta conocidos por el código, con el id sembrado en {@code cat_estado_usuario}.
 */
public enum CodigoEstadoUsuario {
	/** Cuenta operativa. */
	ACTIVO(1L),
	/** Cuenta bloqueada por un administrador. */
	SUSPENDIDO(2L),
	/** Cuenta borrada por RGPD: sin datos identificables. */
	ANONIMIZADO(3L);

	private final long id;

	CodigoEstadoUsuario(long id) {
		this.id = id;
	}

	/**
	 * @return id en {@code cat_estado_usuario}
	 */
	public long id() {
		return id;
	}
}
