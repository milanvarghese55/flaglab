package dev.flaglab.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI flagLabOpenApi() {
        return new OpenAPI().info(new Info()
                .title("FlagLab API")
                .version("v1")
                .description("Feature flag and A/B experimentation engine"));
    }
}
