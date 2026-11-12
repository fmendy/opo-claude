package es.oposiciones.auditoria;

/**
 * Canal por el que se produce un cambio auditado. Los id coinciden con los valores
 * sembrados en {@code cat_origen_cambio} (migración V1).
 */
public enum OrigenCambio {
	/** Petición de la web (cabecera {@code X-Origen-Cliente: WEB}). */
	WEB(1L),
	/** Petición a la API desde otro cliente (app móvil, integraciones). */
	API(2L),
	/** Acción realizada a través del bot de Telegram. */
	TELEGRAM(3L),
	/** Importación masiva de ficheros. */
	IMPORTACION(4L),
	/** Proceso automático sin petición de usuario. */
	SISTEMA(5L);

	private final long id;

	OrigenCambio(long id) {
		this.id = id;
	}

	/**
	 * @return id en {@code cat_origen_cambio}
	 */
	public long id() {
		return id;
	}

	/**
	 * @param id id en {@code cat_origen_cambio}
	 * @return origen correspondiente
	 */
	public static OrigenCambio deId(long id) {
		for (OrigenCambio o : values()) {
			if (o.id == id) {
				return o;
			}
		}
		throw new IllegalArgumentException("Origen de cambio desconocido: " + id);
	}
}
