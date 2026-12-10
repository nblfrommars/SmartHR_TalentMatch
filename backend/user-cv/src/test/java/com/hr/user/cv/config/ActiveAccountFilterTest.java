package com.hr.user.cv.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.hr.user.cv.entity.User;
import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.repository.UserRepository;

class ActiveAccountFilterTest {

    private final UserRepository users = mock(UserRepository.class);
    private final ActiveAccountFilter filter = new ActiveAccountFilter(users);
    private final UUID userId = UUID.randomUUID();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletResponse call(String path, boolean active) throws Exception {
        User user = new User();
        user.setId(userId);
        user.setActive(active);
        when(users.findById(userId)).thenReturn(Optional.of(user));
        Jwt jwt = new Jwt("t", Instant.now(), Instant.now().plusSeconds(60), java.util.Map.of("alg", "none"),
                java.util.Map.of("sub", userId.toString()));
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRequestURI(path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void disabledAccountIsRejectedEvenWithValidToken() throws Exception {
        assertThat(call("/api/v1/attachments", false).getStatus()).isEqualTo(403);
        assertThat(call("/api/v1/attachments", true).getStatus()).isEqualTo(200);
    }

    @Test
    void contextEndpointStillWorksForDisabledAccount() throws Exception {
        assertThat(call(ActiveAccountFilter.CONTEXT_PATH, false).getStatus()).isEqualTo(200);
    }

    @Test
    void enumConstraintListsEveryValueIncludingNewOnes() {
        assertThat(EnumCheckConstraintSync.values(ApplicationStatus.class)).contains("'JOB_REMOVED'", "'APPLIED'");
    }
}
