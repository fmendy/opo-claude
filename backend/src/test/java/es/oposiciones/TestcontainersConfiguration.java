package es.oposiciones;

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
	 * @return contenedor MySQL 8.4 con utf8mb4
	 */
	@Bean
	@ServiceConnection
	MySQLContainer mysqlContainer() {
		return new MySQLContainer(DockerImageName.parse("mysql:8.4"))
				.withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");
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
