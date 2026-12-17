package com.smarthr.gateway.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.net.InetSocketAddress;
import java.security.Principal;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

class GatewayConfigTest {

    @Test
    void clientIpBoQuaCongNguon() {
        // Hai kết nối từ cùng một máy, khác cổng nguồn, phải chung một key rate limit
        String a = GatewayConfig.clientIp(new InetSocketAddress("172.20.0.1", 35158));
        String b = GatewayConfig.clientIp(new InetSocketAddress("172.20.0.1", 41022));
        assertEquals("172.20.0.1", a);
        assertEquals(a, b);
    }

    @Test
    void clientIpKhiKhongCoDiaChi() {
        assertEquals("unknown", GatewayConfig.clientIp(null));
    }

    @Test
    void coMotKeyResolverMacDinh() {
        // RequestRateLimiter cần đúng một KeyResolver mặc định, nếu không gateway không khởi động được
        new ApplicationContextRunner()
                .withUserConfiguration(GatewayConfig.class)
                .run(context -> {
                    assertEquals(2, context.getBeansOfType(KeyResolver.class).size());
                    assertSame(context.getBean("userOrIpKeyResolver"), context.getBean(KeyResolver.class));
                });
    }

    @Test
    void userOrIpKeyResolverUsesPrincipalWhenAuthenticated() {
        GatewayConfig config = new GatewayConfig();
        KeyResolver resolver = config.userOrIpKeyResolver();
        Principal principal = () -> "user-42";
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/jobs")
                        .remoteAddress(new InetSocketAddress("10.0.0.5", 1234))
                        .build())
                .mutate()
                .principal(Mono.just(principal))
                .build();

        assertEquals("user:user-42", resolver.resolve(exchange).block());
    }

    @Test
    void userOrIpKeyResolverFallsBackToClientIpWhenAnonymous() {
        GatewayConfig config = new GatewayConfig();
        KeyResolver resolver = config.userOrIpKeyResolver();
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/jobs")
                        .remoteAddress(new InetSocketAddress("10.0.0.5", 5678))
                        .build());

        assertEquals("ip:10.0.0.5", resolver.resolve(exchange).block());
    }

    @Test
    void ipKeyResolverAlwaysUsesClientIp() {
        GatewayConfig config = new GatewayConfig();
        KeyResolver resolver = config.ipKeyResolver();
        Principal principal = () -> "user-42";
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users/register")
                        .remoteAddress(new InetSocketAddress("192.168.1.9", 4444))
                        .build())
                .mutate()
                .principal(Mono.just(principal))
                .build();

        assertEquals("ip:192.168.1.9", resolver.resolve(exchange).block());
    }
}
