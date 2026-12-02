package com.facecheckin.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FaceCheckinApplication {

    public static void main(String[] args) {
        SpringApplication.run(FaceCheckinApplication.class, args);
    }
}
