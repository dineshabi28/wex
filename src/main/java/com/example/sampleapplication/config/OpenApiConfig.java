package com.example.sampleapplication.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI configuration that adds global headers and API metadata to the Swagger documentation.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Purchase Transaction API")
                        .description("REST API for managing purchase transactions with currency conversion capabilities. "
                                + "Stores transactions in USD and converts to foreign currencies using US Treasury exchange rates.")
                        .version("1.0.0"));
    }

    @Bean
    public OperationCustomizer globalCorrelationIdHeader() {
        return (operation, handlerMethod) -> {
            operation.addParametersItem(new Parameter()
                    .in("header")
                    .name("X-Correlation-Id")
                    .description("Optional correlation ID for request tracing. If not provided, a UUID is generated automatically and returned in the response header.")
                    .required(false)
                    .schema(new io.swagger.v3.oas.models.media.StringSchema()));
            return operation;
        };
    }
}
