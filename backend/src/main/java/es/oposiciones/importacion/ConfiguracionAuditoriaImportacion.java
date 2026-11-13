package es.oposiciones.importacion;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import es.oposiciones.auditoria.RegistroAuditable;
import es.oposiciones.importacion.ImportacionDtos.Lote;

/**
 * Publica el historial de los lotes de importación en la pantalla de auditoría.
 */
@Configuration
public class ConfiguracionAuditoriaImportacion {

	/**
	 * @return historial de importaciones
	 */
	@Bean
	RegistroAuditable<ImportacionLote> historialImportacion() {
		return new RegistroAuditable<>("importacion", ImportacionLote.class, l -> new Lote(l.getId(),
				l.getNombreFichero(), l.getFormato().name(), l.getEstado().name(), l.getFilasTotales(), l.getFilasCorrectas(),
				l.getFilasErroneas(), l.getFilasImportadas(), l.getFechaCreacion(), l.getFechaConfirmacion()));
	}
}
