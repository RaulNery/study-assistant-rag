package io.github.raulnery.studyassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class StudyAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(StudyAssistantApplication.class, args);
    }
}
