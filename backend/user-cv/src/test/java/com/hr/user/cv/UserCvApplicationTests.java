package com.hr.user.cv;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Bí mật không còn giá trị mặc định trong application-local.yaml: test tự đặt giá trị giả
@SpringBootTest(properties = {
        "KEYCLOAK_ADMIN_CLIENT_SECRET=test-secret",
        "MINIO_ACCESS_KEY=test-access",
        "MINIO_SECRET_KEY=test-secret-key",
        "APP_KAFKA_CONSUMER_ENABLED=false"})
class UserCvApplicationTests {

	@Test
	void contextLoads() {
	}

}
