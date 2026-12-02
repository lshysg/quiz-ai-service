package com.example.eduquiz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class QuizAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(QuizAiApplication.class, args);
    }
}
