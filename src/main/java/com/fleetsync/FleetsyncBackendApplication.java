package com.fleetsync;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FleetsyncBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(FleetsyncBackendApplication.class, args);
    }

}
