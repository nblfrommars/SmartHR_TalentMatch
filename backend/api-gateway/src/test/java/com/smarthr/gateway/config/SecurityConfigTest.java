package com.smarthr.gateway.config;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisReactiveAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

import reactor.core.publisher.Mono;

@SpringBootTest(
        classes = {SecurityConfig.class, SecurityConfigTest.TestApp.class},
        properties = {
                "spring.main.web-application-type=reactive",
                "spring.cloud.gateway.enabled=false",
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:8180/realms/smarthr/protocol/openid-connect/certs"
        })
@AutoConfigureWebTestClient
class SecurityConfigTest {

    @Configuration
    @EnableAutoConfiguration(exclude = {RedisAutoConfiguration.class, RedisReactiveAutoConfiguration.class})
    static class TestApp {
        @Bean
        RouterFunction<ServerResponse> testRoutes() {
            return RouterFunctions.route()
                    .GET("/actuator/health", req -> ServerResponse.ok().bodyValue("ok"))
                    .POST("/api/v1/users/register", req -> ServerResponse.ok().bodyValue("ok"))
                    .GET("/api/v1/jobs/123", req -> ServerResponse.ok().bodyValue("ok"))
                    .GET("/ws/notifications", req -> ServerResponse.ok().bodyValue("ok"))
                    .GET("/api/v1/cvs", req -> ServerResponse.ok().bodyValue("ok"))
                    .OPTIONS("/api/v1/cvs", req -> ServerResponse.ok().bodyValue("ok"))
                    .POST("/api/v1/jobs", req -> ServerResponse.ok().bodyValue("ok"))
                    .build();
        }
    }

    @Autowired
    WebTestClient webTestClient;

    @MockBean
    ReactiveJwtDecoder reactiveJwtDecoder;

    @Test
    void permitsPublicEndpointsWithoutAuthentication() {
        webTestClient.get().uri("/actuator/health").exchange().expectStatus().isOk();
        webTestClient.post().uri("/api/v1/users/register").exchange().expectStatus().isOk();
        webTestClient.get().uri("/api/v1/jobs/123").exchange().expectStatus().isOk();
        webTestClient.get().uri("/ws/notifications").exchange().expectStatus().isOk();
        webTestClient.options().uri("/api/v1/cvs").exchange().expectStatus().isOk();
    }

    @Test
    void rejectsProtectedEndpointsWithoutToken() {
        webTestClient.get().uri("/api/v1/cvs").exchange().expectStatus().isUnauthorized();
        webTestClient.post().uri("/api/v1/jobs").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void allowsProtectedEndpointWithValidJwt() {
        Jwt jwt = Jwt.withTokenValue("valid-token")
                .header("alg", "RS256")
                .subject("00000000-0000-0000-0000-000000000001")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claims(c -> c.put("realm_access", Map.of("roles", List.of("USER"))))
                .build();
        when(reactiveJwtDecoder.decode("valid-token")).thenReturn(Mono.just(jwt));

        webTestClient.get().uri("/api/v1/cvs")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void rejectsInvalidOrExpiredJwt() {
        when(reactiveJwtDecoder.decode(anyString())).thenReturn(Mono.error(new BadJwtException("Invalid JWT")));

        webTestClient.get().uri("/api/v1/cvs")
                .header(HttpHeaders.AUTHORIZATION, "Bearer bad-token")
                .exchange()
                .expectStatus().isUnauthorized();
    }
}
