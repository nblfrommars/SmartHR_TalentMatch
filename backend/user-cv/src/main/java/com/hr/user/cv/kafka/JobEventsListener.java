package com.hr.user.cv.kafka;

import java.util.Set;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hr.user.cv.service.JobApplicationService;
import com.hr.user.cv.service.JobInvitationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Nghe job.events của job-service:
 * - job.deleted: các đơn còn đang xét chuyển sang JOB_REMOVED (ứng viên nhận thông báo).
 * - job.closed / job.expired / job.deleted: lời mời ứng tuyển đang chờ hết hiệu lực (EXPIRED).
 * Xử lý lại cùng một event không đổi gì thêm (đơn / lời mời đã kết thúc được bỏ qua).
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.kafka.consumer-enabled", havingValue = "true", matchIfMissing = true)
public class JobEventsListener {

    static final String TOPIC = "job.events";
    static final String JOB_DELETED = "job.deleted";
    static final Set<String> JOB_GONE = Set.of("job.closed", "job.expired", JOB_DELETED);

    private final ObjectMapper objectMapper;
    private final JobApplicationService applicationService;
    private final JobInvitationService invitationService;

    @KafkaListener(topics = TOPIC, groupId = "${app.kafka.consumer-group:user-cv}")
    public void onMessage(String payload) {
        UUID jobId;
        String type;
        try {
            JsonNode envelope = objectMapper.readTree(payload);
            type = envelope.path("type").asText();
            if (!JOB_GONE.contains(type)) {
                return;
            }
            jobId = UUID.fromString(envelope.path("data").path("id").asText());
        } catch (Exception ex) {
            // Message hỏng: bỏ qua (không chặn cả partition), ghi log để kiểm tra
            log.warn("Bỏ qua message không đọc được trên {}: {}", TOPIC, ex.getMessage());
            return;
        }
        invitationService.expireForJob(jobId);
        if (JOB_DELETED.equals(type)) {
            applicationService.onJobDeleted(jobId);
        }
    }
}
