package es.oposiciones.comun.seguridad;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Límites de peticiones (plan §10). Cada valor es el número de peticiones permitidas en su
 * periodo; se recargan de forma continua (Bucket4j, en memoria).
 *
 * @param habilitado        si se aplican (desactivados en las pruebas salvo en las suyas)
 * @param aleatoriaAnonimo  preguntas aleatorias por minuto e IP sin sesión
 * @param aleatoriaUsuario  preguntas aleatorias por minuto y usuario
 * @param corregirAnonimo   correcciones por minuto e IP sin sesión
 * @param corregirUsuario   correcciones por minuto y usuario
 * @param acceso            solicitudes y canjes de enlaces de acceso por minuto e IP
 * @param estadoTelegram    consultas del estado del acceso por Telegram por minuto e IP
 * @param examenesAnonimo   exámenes descargados o corregidos sin sesión por hora e IP
 * @param examenesUsuario   exámenes descargados, empezados o corregidos por hora y usuario
 * @param reportes          reportes por hora y usuario
 * @param importaciones     ficheros subidos para importar por hora y usuario
 * @param exportaciones     descargas de «mis datos» (RGPD) por hora y usuario
 * @param retiradas         solicitudes de retirada por derechos de autor por hora (IP o usuario)
 * @param contactos         mensajes de contacto por hora (IP o usuario)
 */
@ConfigurationProperties("opo.limites")
public record PropiedadesLimites(
		@DefaultValue("true") boolean habilitado,
		@DefaultValue("30") int aleatoriaAnonimo,
		@DefaultValue("120") int aleatoriaUsuario,
		@DefaultValue("60") int corregirAnonimo,
		@DefaultValue("240") int corregirUsuario,
		@DefaultValue("10") int acceso,
		@DefaultValue("60") int estadoTelegram,
		@DefaultValue("10") int examenesAnonimo,
		@DefaultValue("60") int examenesUsuario,
		@DefaultValue("20") int reportes,
		@DefaultValue("10") int importaciones,
		@DefaultValue("10") int exportaciones,
		@DefaultValue("5") int retiradas,
		@DefaultValue("5") int contactos) {
}
