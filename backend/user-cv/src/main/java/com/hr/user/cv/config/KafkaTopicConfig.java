package com.hr.user.cv.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import com.hr.user.cv.event.CVProfileEventType;
import com.hr.user.cv.event.JobApplicationEventType;

@Configuration
@ConditionalOnProperty(name = "app.kafka.create-topics", havingValue = "true", matchIfMissing = true)
public class KafkaTopicConfig {

    @Bean
    NewTopic cvProfileEventsTopic(@Value("${app.kafka.partitions:3}") int partitions,
            @Value("${app.kafka.replicas:1}") int replicas) {
        return TopicBuilder.name(CVProfileEventType.TOPIC)
                .partitions(partitions)
                .replicas(replicas)
                .build();
    }

    @Bean
    NewTopic jobApplicationEventsTopic(@Value("${app.kafka.partitions:3}") int partitions,
            @Value("${app.kafka.replicas:1}") int replicas) {
        return TopicBuilder.name(JobApplicationEventType.TOPIC)
                .partitions(partitions)
                .replicas(replicas)
                .build();
    }

    /** DLQ của consumer job.events trong user-cv (xem KafkaConsumerErrorConfig). */
    @Bean
    NewTopic jobEventsUserCvDlqTopic(@Value("${app.kafka.replicas:1}") int replicas) {
        return TopicBuilder.name("job.events" + KafkaConsumerErrorConfig.DLQ_SUFFIX)
                .partitions(1)
                .replicas(replicas)
                .build();
    }
}
