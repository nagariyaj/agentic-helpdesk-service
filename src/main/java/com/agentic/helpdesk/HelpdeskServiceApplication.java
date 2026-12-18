
package com.agentic.helpdesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class HelpdeskServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(
				HelpdeskServiceApplication.class, args
		);
	}
}
