package com.moneyguard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MoneyguardApplication {

	public static void main(String[] args) {
		SpringApplication.run(MoneyguardApplication.class, args);
	}

}
