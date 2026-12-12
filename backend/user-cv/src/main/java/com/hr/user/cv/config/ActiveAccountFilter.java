package com.hr.user.cv.config;

import java.io.IOException;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import com.hr.user.cv.repository.UserRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tài khoản đã bị khóa (ADMIN từ chối HR, hoặc bị đánh dấu xóa) thì token còn hạn cũng không dùng được nữa.
 * Access token hợp lệ tối đa vài phút sau khi bị khóa; trước đây trong khoảng đó vẫn upload file, ứng tuyển được.
 * Riêng {@code GET /api/v1/users/me/context} vẫn cho qua để giao diện hiện được trạng thái tài khoản.
 *
 * Không đánh dấu @Component: Spring Boot sẽ tự đăng ký thêm một lần làm servlet filter (chạy trước khi
 * xác thực token). Filter được gắn vào chuỗi security trong {@link SecurityConfig}.
 */
public class ActiveAccountFilter extends OncePerRequestFilter {

    static final String CONTEXT_PATH = "/api/v1/users/me/context";

    private final UserRepository userRepository;

    public ActiveAccountFilter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt && !CONTEXT_PATH.equals(request.getRequestURI())) {
            UUID userId = parse(jwt.getToken().getSubject());
            boolean locked = userId != null && userRepository.findById(userId)
                    .map(user -> !user.isActive() || user.isDeleted())
                    .orElse(false);
            if (locked) {
                response.setStatus(HttpStatus.FORBIDDEN.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding("UTF-8");
                response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Account is disabled\",\"path\":\""
                        + request.getRequestURI().replace("\"", "") + "\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static UUID parse(String subject) {
        try {
            return subject == null ? null : UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
