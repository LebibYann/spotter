package io.github.lebibyann.spotter;

import org.springframework.boot.SpringApplication;

public class TestSpotterApplication {

	public static void main(String[] args) {
		SpringApplication.from(SpotterApplication::main)
			.with(TestcontainersConfiguration.class)
			.withAdditionalProfiles("local")
			.run(args);
	}

}
