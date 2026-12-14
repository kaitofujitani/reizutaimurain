package com.example.reizutaimurain;

import org.springframework.boot.SpringApplication;

public class TestReizutaimurainApplication {

	public static void main(String[] args) {
		SpringApplication.from(ReizutaimurainApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
