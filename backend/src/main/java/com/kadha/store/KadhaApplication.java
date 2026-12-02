package com.kadha.store;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class KadhaApplication {
    public static void main(String[] args) {
        SpringApplication.run(KadhaApplication.class, args);
    }
}
