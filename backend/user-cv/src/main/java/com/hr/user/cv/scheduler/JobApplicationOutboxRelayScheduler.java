package com.hr.user.cv.scheduler;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hr.user.cv.entity.JobApplicationOutbox;
import com.hr.user.cv.event.JobApplicationEventType;
import com.hr.user.cv.repository.JobApplicationOutboxRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class JobApplicationOutboxRelayScheduler {

    private static final int BATCH_SIZE = 50;

    private final JobApplicationOutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.outbox.retention-days:7}")
    private int retentionDays;

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void publishPendingEvents() {
        List<JobApplicationOutbox> events = outboxRepository.lockUnpublished(BATCH_SIZE);
        for (JobApplicationOutbox event : events) {
            try {
                ProducerRecord<String, String> record = new ProducerRecord<>(
                        JobApplicationEventType.TOPIC,
                        event.getAggregateId().toString(),
                        event.getPayload());
                record.headers().add("event-type", event.getEventType().getBytes(StandardCharsets.UTF_8));
                kafkaTemplate.send(record).get(5, TimeUnit.SECONDS);
                event.setPublished(true);
            } catch (Exception ex) {
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                log.error("Failed to publish event {} ({}); will retry", event.getId(), event.getEventType(), ex);
                break;
            }
        }
    }

    /** Xóa event đã gửi sau {@code app.outbox.retention-days} ngày (mặc định 7), giống job-service. */
    @Scheduled(cron = "${app.outbox.purge-cron:0 40 3 * * *}")
    @Transactional
    public void purgePublishedEvents() {
        int deleted = outboxRepository.deletePublishedBefore(OffsetDateTime.now().minusDays(retentionDays));
        if (deleted > 0) {
            log.info("Purged {} published job_application_outbox row(s)", deleted);
        }
    }
}
