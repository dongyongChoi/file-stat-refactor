package com.toyproject.filestatrefactor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@EnableJpaAuditing
@ConfigurationPropertiesScan
@SpringBootApplication
public class FileStatRefactorApplication {

    public static void main(String[] args) {
        SpringApplication.run(FileStatRefactorApplication.class, args);
    }

}
