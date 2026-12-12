package com.smarthr.gateway.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.net.InetSocketAddress;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;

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
}
