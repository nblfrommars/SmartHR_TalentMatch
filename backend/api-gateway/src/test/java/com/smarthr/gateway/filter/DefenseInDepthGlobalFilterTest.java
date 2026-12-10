package com.smarthr.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.WebsocketRoutingFilter;
import org.springframework.core.Ordered;

class DefenseInDepthGlobalFilterTest {

    @Test
    void runsBeforeHttpAndWebSocketRoutingFilters() {
        int order = new DefenseInDepthGlobalFilter().getOrder();
        // NettyRoutingFilter chạy ở LOWEST_PRECEDENCE, WebsocketRoutingFilter ở LOWEST_PRECEDENCE - 1
        assertThat(order).isLessThan(Ordered.LOWEST_PRECEDENCE - 1);
        assertThat(order).isLessThan(new WebsocketRoutingFilter(null, null, null).getOrder());
    }
}
