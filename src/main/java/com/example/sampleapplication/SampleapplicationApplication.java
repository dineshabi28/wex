package com.example.sampleapplication;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class SampleapplicationApplication {

    public static void main(String[] args) {
        SpringApplication.run(SampleapplicationApplication.class, args);
    }
}
