package com.bharat.ticketbook;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TicketbookApplication {

	public static void main(String[] args) {
		SpringApplication.run(TicketbookApplication.class, args);
	}

}
