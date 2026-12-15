package com.example.reizutaimurain;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling // 期限切れのトークンの記録を定期的に消す（TokenService）
public class ReizutaimurainApplication {

	public static void main(String[] args) {
		SpringApplication.run(ReizutaimurainApplication.class, args);
	}

}
