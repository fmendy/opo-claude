package es.oposiciones.empresa;

import es.oposiciones.catalogo.ValorFijo;
import jakarta.persistence.Converter;

/**
 * Catálogos de empresa que interpreta el código. Los ids coinciden con la siembra de
 * {@code cat_estado_empresa} (V1) y {@code cat_rol_empresa} (V17) y
 * {@code cat_estado_invitacion} (V18).
 */
public final class CatalogosEmpresa {

	private CatalogosEmpresa() {
	}

	/** Estado de verificación de una empresa. */
	public enum EstadoEmpresa implements ValorFijo {
		/** Recién registrada; un administrador debe revisarla. */
		PENDIENTE_VERIFICACION(1),
		/** Verificada: sus miembros tienen el rol EMPRESA. */
		VERIFICADA(2),
		/** Rechazada con motivo; el propietario puede corregir los datos y volver a enviarla. */
		RECHAZADA(3),
		/** Suspendida por un administrador; sus miembros pierden el rol EMPRESA. */
		SUSPENDIDA(4);

		private final long id;

		EstadoEmpresa(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Rol de un usuario dentro de una empresa. */
	public enum RolEmpresa implements ValorFijo {
		/** Dio de alta la empresa; gestiona los gestores y sus datos. */
		PROPIETARIO(1),
		/** Gestiona grupos, preguntas y plantillas de la empresa. */
		GESTOR(2);

		private final long id;

		RolEmpresa(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Estado de una invitación a un grupo ({@code cat_estado_invitacion}, V18). */
	public enum EstadoInvitacion implements ValorFijo {
		/** Enviada; el opositor aún no ha respondido. */
		PENDIENTE(1),
		/** Aceptada: el opositor entró en el grupo. */
		ACEPTADA(2),
		/** Rechazada por el opositor. */
		RECHAZADA(3),
		/** Retirada por la empresa o por borrarse el grupo. */
		CANCELADA(4);

		private final long id;

		EstadoInvitacion(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link EstadoInvitacion}. */
	@Converter(autoApply = true)
	public static class ConversorEstadoInvitacion extends ValorFijo.Conversor<EstadoInvitacion> {
		/** Constructor. */
		public ConversorEstadoInvitacion() {
			super(EstadoInvitacion.class);
		}
	}

	/** Conversor de {@link EstadoEmpresa}. */
	@Converter(autoApply = true)
	public static class ConversorEstado extends ValorFijo.Conversor<EstadoEmpresa> {
		/** Constructor. */
		public ConversorEstado() {
			super(EstadoEmpresa.class);
		}
	}

	/** Conversor de {@link RolEmpresa}. */
	@Converter(autoApply = true)
	public static class ConversorRol extends ValorFijo.Conversor<RolEmpresa> {
		/** Constructor. */
		public ConversorRol() {
			super(RolEmpresa.class);
		}
	}
}
