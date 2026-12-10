package com.hr.user.cv.integration;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import lombok.RequiredArgsConstructor;

/**
 * Gọi Keycloak Admin API bằng service account {@code smarthr-admin-service} (quyền manage-users).
 * Lỗi HTTP của Keycloak được ném nguyên dạng {@link org.springframework.web.client.RestClientResponseException}
 * để tầng service quyết định trả mã lỗi nào cho client.
 */
@Component
@RequiredArgsConstructor
public class KeycloakAdminClient {

    private final RestClient.Builder restClientBuilder;

    @Value("${keycloak.admin.base-url:http://localhost:8180}")
    private String baseUrl;

    @Value("${keycloak.admin.realm:smarthr}")
    private String realm;

    @Value("${keycloak.admin.client-id:smarthr-admin-service}")
    private String clientId;

    // Không có giá trị mặc định: secret phải được cấu hình (KEYCLOAK_ADMIN_CLIENT_SECRET)
    @Value("${keycloak.admin.client-secret}")
    private String clientSecret;

    /**
     * Tạo user và gán realm role.
     *
     * @param temporaryPassword true: Keycloak bắt đổi mật khẩu ở lần đăng nhập đầu (user do ADMIN tạo)
     * @param role realm role cần gán; null = chưa gán role nào (HR đang chờ duyệt)
     * @return id của user trên Keycloak (cũng là {@code sub} trong token)
     */
    public String createUser(String username, String email, String fullName, String password,
            boolean temporaryPassword, String role) {
        String accessToken = getServiceToken();
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("username", username);
        user.put("email", email);
        user.put("emailVerified", true);
        user.put("enabled", true);
        user.put("requiredActions", temporaryPassword ? List.of("UPDATE_PASSWORD") : List.of());
        user.put("firstName", fullName == null ? "" : fullName);
        user.put("credentials", List.of(Map.of(
                "type", "password",
                "value", password,
                "temporary", temporaryPassword)));

        URI location = restClientBuilder.build()
                .post()
                .uri(baseUrl + "/admin/realms/{realm}/users", realm)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .toBodilessEntity()
                .getHeaders()
                .getLocation();

        if (location == null) {
            throw new IllegalStateException("Keycloak did not return the created user location");
        }

        String userId = location.getPath().substring(location.getPath().lastIndexOf('/') + 1);
        if (role != null) {
            try {
                assignRealmRole(accessToken, userId, role);
            } catch (RuntimeException ex) {
                // Gán role lỗi: xóa user vừa tạo, nếu không username / email bị giữ mãi (đăng ký lại báo trùng)
                try {
                    deleteUser(userId);
                } catch (RuntimeException cleanup) {
                    ex.addSuppressed(cleanup);
                }
                throw ex;
            }
        }
        return userId;
    }

    public void assignRealmRole(String userId, String roleName) {
        assignRealmRole(getServiceToken(), userId, roleName);
    }

    /** Khóa / mở khóa đăng nhập. Token đã cấp vẫn dùng được tới khi hết hạn (tối đa vài phút). */
    public void setEnabled(String userId, boolean enabled) {
        restClientBuilder.build()
                .put()
                .uri(baseUrl + "/admin/realms/{realm}/users/{userId}", realm, userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + getServiceToken())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", enabled))
                .retrieve()
                .toBodilessEntity();
    }

    /** Hủy mọi phiên đăng nhập (refresh token) của user: không lấy được access token mới nữa. */
    public void logout(String userId) {
        restClientBuilder.build()
                .post()
                .uri(baseUrl + "/admin/realms/{realm}/users/{userId}/logout", realm, userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + getServiceToken())
                .retrieve()
                .toBodilessEntity();
    }

    public void deleteUser(String userId) {
        String accessToken = getServiceToken();
        restClientBuilder.build()
                .delete()
                .uri(baseUrl + "/admin/realms/{realm}/users/{userId}", realm, userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .toBodilessEntity();
    }

    private String getServiceToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        Map<String, Object> response = restClientBuilder.build()
                .post()
                .uri(baseUrl + "/realms/{realm}/protocol/openid-connect/token", realm)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        Object token = response == null ? null : response.get("access_token");
        if (token == null) {
            throw new IllegalStateException("Keycloak did not return an access token");
        }
        return token.toString();
    }

    private void assignRealmRole(String accessToken, String userId, String roleName) {
        Map<String, Object> role = restClientBuilder.build()
                .get()
                .uri(baseUrl + "/admin/realms/{realm}/roles/{roleName}", realm, roleName)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        restClientBuilder.build()
                .post()
                .uri(baseUrl + "/admin/realms/{realm}/users/{userId}/role-mappings/realm", realm, userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ArrayList<>(List.of(role)))
                .retrieve()
                .toBodilessEntity();
    }
}
