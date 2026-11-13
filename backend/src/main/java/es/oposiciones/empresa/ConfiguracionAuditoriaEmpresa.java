package es.oposiciones.empresa;

import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import es.oposiciones.auditoria.RegistroAuditable;

/**
 * Publica el historial de empresas en la pantalla de auditoría.
 */
@Configuration
public class ConfiguracionAuditoriaEmpresa {

	/**
	 * @return registro de empresa para el historial
	 */
	@Bean
	RegistroAuditable<Empresa> historialEmpresa() {
		return new RegistroAuditable<>("empresa", Empresa.class, e -> Map.of(
				"id", e.getId(),
				"nombre", e.getNombre(),
				"identificadorFiscal", e.getIdentificadorFiscal(),
				"estado", e.getEstado().name(),
				"motivoEstado", e.getMotivoEstado() == null ? "" : e.getMotivoEstado()));
	}

	/**
	 * @return registro de grupo para el historial
	 */
	@Bean
	RegistroAuditable<Grupo> historialGrupo() {
		return new RegistroAuditable<>("grupo", Grupo.class, g -> Map.of(
				"id", g.getId(),
				"empresaId", g.getEmpresaId(),
				"titulo", g.getTitulo(),
				"activo", g.isActivo()));
	}
}
