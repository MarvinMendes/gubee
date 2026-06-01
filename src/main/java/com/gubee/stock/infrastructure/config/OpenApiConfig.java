package com.gubee.stock.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI gubeeOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Gubee Stock Reconciliation API")
                .description("Service for ingesting marketplace stock/order events and exposing reconciled inventory")
                .version("v1")
                .contact(new Contact().name("Gubee Engineering"))
                .license(new License().name("Proprietary")));
    }
}
