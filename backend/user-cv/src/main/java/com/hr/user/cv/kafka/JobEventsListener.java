package com.hr.user.cv.kafka;

import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hr.user.cv.service.JobApplicationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Nghe job.events của job-service. Hiện chỉ cần job.deleted: HR xóa job thì các đơn còn đang xét chuyển
 * sang JOB_REMOVED và ứng viên nhận thông báo (trước đây đơn kẹt ở APPLIED mãi).
 * Xử lý lại cùng một event không đổi gì thêm (đơn đã JOB_REMOVED được bỏ qua).
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.kafka.consumer-enabled", havingValue = "true", matchIfMissing = true)
public class JobEventsListener {

    static final String TOPIC = "job.events";
    static final String JOB_DELETED = "job.deleted";

    private final ObjectMapper objectMapper;
    private final JobApplicationService applicationService;

    @KafkaListener(topics = TOPIC, groupId = "${app.kafka.consumer-group:user-cv}")
    public void onMessage(String payload) {
        UUID jobId;
        try {
            JsonNode envelope = objectMapper.readTree(payload);
            if (!JOB_DELETED.equals(envelope.path("type").asText())) {
                return;
            }
            jobId = UUID.fromString(envelope.path("data").path("id").asText());
        } catch (Exception ex) {
            // Message hỏng: bỏ qua (không chặn cả partition), ghi log để kiểm tra
            log.warn("Bỏ qua message không đọc được trên {}: {}", TOPIC, ex.getMessage());
            return;
        }
        applicationService.onJobDeleted(jobId);
    }
}
