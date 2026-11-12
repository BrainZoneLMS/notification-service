package com.lms.notification.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Cấu hình Topology RabbitMQ: Topic Exchange, Consumer Queue, DLX, DLQ và Bindings (ADR-001).
 */
@Configuration
public class RabbitMQConfig {

    @Value("${lms.notification.rabbitmq.exchange:lms.events}")
    private String exchangeName;

    @Value("${lms.notification.rabbitmq.queue:notification.events.queue}")
    private String queueName;

    @Value("${lms.notification.rabbitmq.dlx:lms.events.dlx}")
    private String dlxName;

    @Value("${lms.notification.rabbitmq.dlq:lms.events.dlq}")
    private String dlqName;

    @Bean
    public TopicExchange notificationExchange() {
        return new TopicExchange(exchangeName, true, false);
    }

    @Bean
    public TopicExchange notificationDlx() {
        return new TopicExchange(dlxName, true, false);
    }

    @Bean
    public Queue notificationDlq() {
        return QueueBuilder.durable(dlqName).build();
    }

    @Bean
    public Binding dlqBinding() {
        return BindingBuilder.bind(notificationDlq())
                .to(notificationDlx())
                .with("#");
    }

    @Bean
    public Queue notificationQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-dead-letter-exchange", dlxName);
        args.put("x-dead-letter-routing-key", dlqName);
        return QueueBuilder.durable(queueName)
                .withArguments(args)
                .build();
    }

    // Bindings cho 15 sự kiện từ 5 core microservices
    @Bean
    public Binding authEventsBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("auth.#");
    }

    @Bean
    public Binding courseModerationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("course.moderation.#");
    }

    @Bean
    public Binding courseContentUpdatedBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("course.content.updated");
    }

    @Bean
    public Binding enrollmentEventsBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("enrollment.#");
    }

    @Bean
    public Binding assessmentQuizBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("assessment.quiz.submitted");
    }

    @Bean
    public Binding communityQaBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("community.qa.#");
    }

    @Bean
    public Binding communityReviewBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("community.review.#");
    }

    @Bean
    public Binding communityAnnouncementBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with("community.announcement.#");
    }

    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
