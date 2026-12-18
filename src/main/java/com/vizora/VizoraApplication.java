package com.vizora;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VizoraApplication {

    public static void main(String[] args) {
        SpringApplication.run(VizoraApplication.class, args);
    }
}