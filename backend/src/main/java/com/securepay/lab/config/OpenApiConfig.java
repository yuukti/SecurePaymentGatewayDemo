package com.securepay.lab.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "BearerAuth";

    @Bean
    public OpenAPI securePayOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SecurePay Integrity Lab API")
                        .version("1.0.0")
                        .description("Enterprise Secure Payment, Identity Protection, India DPDP Act 2023 & VAPT Demonstration API. " +
                                "Authenticate via POST /api/v1/auth/login and authorize with the returned RS256 Bearer JWT.")
                        .contact(new Contact().name("SecurePay Security Engineering").email("security@securepay.demo"))
                        .license(new License().name("Proprietary Demonstration License")))
                .servers(List.of(
                        new Server().url("https://localhost").description("HTTPS TLS 1.3 via Nginx Reverse Proxy"),
                        new Server().url("http://localhost:8080").description("Direct Local Backend (Dev Only)")
                ))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Paste the RS256 accessToken returned by POST /api/v1/auth/login")));
    }
}
