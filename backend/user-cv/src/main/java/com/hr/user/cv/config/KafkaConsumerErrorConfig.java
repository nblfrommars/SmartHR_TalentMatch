package com.hr.user.cv.config;

import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Consumer của user-cv (job.events): lỗi thì thử lại 5 lần, cách nhau 2 giây; vẫn lỗi thì đẩy message sang
 * {@code <topic>.user-cv.DLQ} thay vì bỏ qua (trước đây Spring Kafka log rồi bỏ, dữ liệu lệch vĩnh viễn).
 * Spring Boot tự gắn bean CommonErrorHandler này vào listener container mặc định.
 */
@Configuration
public class KafkaConsumerErrorConfig {

    public static final String DLQ_SUFFIX = ".user-cv.DLQ";

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + DLQ_SUFFIX, -1));
        return new DefaultErrorHandler(recoverer, new FixedBackOff(2000L, 5));
    }
}
