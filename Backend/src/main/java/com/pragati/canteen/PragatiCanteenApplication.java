package com.pragati.canteen;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Pragati University Canteen Order App
 * Core Spring Boot Application Entry Point
 */
@EnableAsync
@EnableScheduling
@SpringBootApplication
public class PragatiCanteenApplication {

    public static void main(String[] args) {
        SpringApplication.run(PragatiCanteenApplication.class, args);
    }
}

