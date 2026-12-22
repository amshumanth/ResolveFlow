package com.resolveflow.helpdesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SlaHelpdeskApplication {

    public static void main(String[] args) {
        SpringApplication.run(SlaHelpdeskApplication.class, args);
    }
}
