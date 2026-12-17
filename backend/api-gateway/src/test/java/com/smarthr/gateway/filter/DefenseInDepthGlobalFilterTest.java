package com.smarthr.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.WebsocketRoutingFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

class DefenseInDepthGlobalFilterTest {

    private final DefenseInDepthGlobalFilter filter = new DefenseInDepthGlobalFilter();

    @Test
    void runsBeforeHttpAndWebSocketRoutingFilters() {
        int order = filter.getOrder();
        // NettyRoutingFilter chạy ở LOWEST_PRECEDENCE, WebsocketRoutingFilter ở LOWEST_PRECEDENCE - 1
        assertThat(order).isLessThan(Ordered.LOWEST_PRECEDENCE - 1);
        assertThat(order).isLessThan(new WebsocketRoutingFilter(null, null, null).getOrder());
    }

    @Test
    void stripsSpoofedIdentityHeadersForUnauthenticatedRequests() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/ws/notifications")
                .header("X-User-Id", "spoofed-user")
                .header("X-User-Role", "ADMIN")
                .header("X-Company-Id", "spoofed-company")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        HttpHeaders reqHeaders = forwarded.get().getRequest().getHeaders();
        assertThat(reqHeaders.getFirst("X-User-Id")).isEmpty();
        assertThat(reqHeaders.getFirst("X-User-Role")).isEmpty();
        assertThat(reqHeaders.containsKey("X-Company-Id")).isFalse();
        assertThat(reqHeaders.getFirst("X-Correlation-Id")).isNotBlank();

        HttpHeaders resHeaders = forwarded.get().getResponse().getHeaders();
        assertThat(resHeaders.getFirst("X-Correlation-Id")).isEqualTo(reqHeaders.getFirst("X-Correlation-Id"));
        assertThat(resHeaders.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(resHeaders.getFirst("X-Frame-Options")).isEqualTo("DENY");
        assertThat(resHeaders.getFirst("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(resHeaders.getFirst("Content-Security-Policy")).isEqualTo("default-src 'none'");
    }

    @Test
    void propagatesAuthenticatedJwtSubjectAndAllowedRoleAndStripsSpoofedHeaders() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/jobs/my")
                .header("X-User-Id", "attacker")
                .header("X-User-Role", "ADMIN")
                .header("X-Company-Id", "attacker-co")
                .header("X-Correlation-Id", "corr-123")
                .build();
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject("user-uuid-1")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claims(c -> c.putAll(Map.of("realm_access", Map.of("roles", List.of("offline_access", "HR")))))
                .build();
        JwtAuthenticationToken auth = new JwtAuthenticationToken(jwt, List.of(
                new SimpleGrantedAuthority("ROLE_offline_access"),
                new SimpleGrantedAuthority("ROLE_HR")));
        ServerWebExchange exchange = MockServerWebExchange.from(request).mutate()
                .principal(Mono.<Principal>just(auth))
                .build();
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        }).block();

        HttpHeaders reqHeaders = forwarded.get().getRequest().getHeaders();
        assertThat(reqHeaders.getFirst("X-User-Id")).isEqualTo("user-uuid-1");
        assertThat(reqHeaders.getFirst("X-User-Role")).isEqualTo("HR");
        assertThat(reqHeaders.containsKey("X-Company-Id")).isFalse();
        assertThat(reqHeaders.getFirst("X-Correlation-Id")).isEqualTo("corr-123");
        assertThat(forwarded.get().getResponse().getHeaders().getFirst("X-Correlation-Id")).isEqualTo("corr-123");
    }

    @Test
    void leavesRoleEmptyWhenJwtHasNoRecognizedRole() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/cvs").build();
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject("user-uuid-2")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        JwtAuthenticationToken auth = new JwtAuthenticationToken(jwt, List.of(
                new SimpleGrantedAuthority("ROLE_offline_access")));
        ServerWebExchange exchange = MockServerWebExchange.from(request).mutate()
                .principal(Mono.<Principal>just(auth))
                .build();
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        }).block();

        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo("user-uuid-2");
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Role")).isEmpty();
    }
}
