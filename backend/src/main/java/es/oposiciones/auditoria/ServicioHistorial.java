package es.oposiciones.auditoria;

import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import jakarta.persistence.EntityManager;

/**
 * Consulta el historial completo (Envers) de un registro para la pantalla de auditoría.
 */
@Service
public class ServicioHistorial {

	private final EntityManager em;
	private final Map<String, RegistroAuditable<?>> registros;

	/**
	 * @param em        gestor de entidades
	 * @param registros entidades consultables publicadas por cada módulo
	 */
	public ServicioHistorial(EntityManager em, List<RegistroAuditable<?>> registros) {
		this.em = em;
		this.registros = registros.stream().collect(Collectors.toMap(RegistroAuditable::nombre, Function.identity()));
	}

	/**
	 * @param entidad nombre público de la entidad
	 * @param id      id del registro
	 * @return revisiones de la más antigua a la más reciente
	 */
	@Transactional(readOnly = true)
	public List<EntradaHistorial> historial(String entidad, long id) {
		RegistroAuditable<?> registro = registros.get(entidad);
		if (registro == null) {
			throw ErrorNegocio.noEncontrado("una entidad auditable llamada", entidad);
		}
		@SuppressWarnings("unchecked")
		List<Object[]> filas = AuditReaderFactory.get(em).createQuery()
				.forRevisionsOfEntity(registro.clase(), false, true)
				.add(AuditEntity.id().eq(id))
				.addOrder(AuditEntity.revisionNumber().asc())
				.getResultList();
		return filas.stream().map(f -> {
			RevisionAuditoria rev = (RevisionAuditoria) f[1];
			return new EntradaHistorial(rev.getId(), rev.getFecha().toInstant(ZoneOffset.UTC), rev.getUsuarioId(),
					rev.getIp(), OrigenCambio.deId(rev.getOrigenCambioId()), operacion((RevisionType) f[2]),
					rev.getMotivo(), registro.convertir(f[0]));
		}).toList();
	}

	private static String operacion(RevisionType tipo) {
		return switch (tipo) {
			case ADD -> "ALTA";
			case MOD -> "MODIFICACION";
			case DEL -> "BAJA";
		};
	}

	/**
	 * @return nombres de las entidades consultables
	 */
	public List<String> entidades() {
		return registros.keySet().stream().sorted().toList();
	}
}
