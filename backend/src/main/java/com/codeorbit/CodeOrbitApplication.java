package com.codeorbit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class CodeOrbitApplication {
    public static void main(String[] args) {
        SpringApplication.run(CodeOrbitApplication.class, args);
    }
}
