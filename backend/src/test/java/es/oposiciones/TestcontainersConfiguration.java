package es.oposiciones;

import java.util.Map;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import es.oposiciones.telegram.ClienteTelegramFalso;

/**
 * MySQL real (la misma versión que en producción) para las pruebas de integración.
 * El contenedor se reutiliza entre clases de prueba del mismo contexto.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	/**
	 * La base de datos se desecha al terminar, así que no necesita durabilidad: los datos van en
	 * memoria (tmpfs) y cada commit no espera a escribir en disco. Con miles de transacciones
	 * pequeñas (la carga del contenido inicial crea cada pregunta en la suya) es varias veces más
	 * rápido, sin cambiar el comportamiento de MySQL que prueban los tests.
	 *
	 * @return contenedor MySQL 8.4 con utf8mb4
	 */
	@Bean
	@ServiceConnection
	MySQLContainer mysqlContainer() {
		return new MySQLContainer(DockerImageName.parse("mysql:8.4"))
				.withTmpFs(Map.of("/var/lib/mysql", "rw"))
				.withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci",
						"--innodb-flush-log-at-trx-commit=0", "--sync-binlog=0", "--skip-log-bin",
						"--innodb-doublewrite=OFF");
	}

	/**
	 * @return cliente de Telegram que no sale a la red
	 */
	@Bean
	@Primary
	ClienteTelegramFalso clienteTelegramFalso() {
		return new ClienteTelegramFalso();
	}
}
