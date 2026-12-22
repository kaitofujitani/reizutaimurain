package com.example.reizutaimurain;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18"));
	}

	/** 画像の保存先は S3（S3ImageStorage）につながず、メモリーに持つ偽物にする。CI に AWS の鍵を渡さずに済む */
	@Bean
	@Primary
	FakeImageStorage fakeImageStorage() {
		return new FakeImageStorage();
	}

}
