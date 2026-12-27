package com.reservas.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.reservas.api.platform.PlatformCommands;

@SpringBootApplication
public class ApiApplication {

	public static void main(String[] args) {
		if (PlatformCommands.isRequested(args)) {
			System.exit(PlatformCommands.runAlone(ApiApplication.class, args));
		}
		SpringApplication.run(ApiApplication.class, args);
	}

}
