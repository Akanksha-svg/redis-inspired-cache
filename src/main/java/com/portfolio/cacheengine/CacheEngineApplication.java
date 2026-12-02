package com.portfolio.cacheengine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CacheEngineApplication {
    public static void main(String[] args) {
        SpringApplication.run(CacheEngineApplication.class, args);
    }
}
