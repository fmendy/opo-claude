package es.oposiciones.usuario.acceso;

/**
 * Tipos de token de un solo uso, con el id sembrado en {@code cat_tipo_token}.
 */
public enum TipoToken {
	/** Vincula una sesión web pendiente con un chat de Telegram (fase 1). */
	VINCULACION_TELEGRAM(1L),
	/** Enlace que da acceso a la web una sola vez. */
	ACCESO_UNICO(2L);

	private final long id;

	TipoToken(long id) {
		this.id = id;
	}

	/**
	 * @return id en {@code cat_tipo_token}
	 */
	public long id() {
		return id;
	}
}
