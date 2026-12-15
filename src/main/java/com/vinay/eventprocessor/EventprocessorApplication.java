package com.vinay.eventprocessor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EventprocessorApplication {

	public static void main(String[] args) {
		SpringApplication.run(EventprocessorApplication.class, args);
	}

}
