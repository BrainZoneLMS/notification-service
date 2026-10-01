package com.lms.notification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.concurrent.Executor;

/**
 * Cấu hình Executor cho tác vụ gửi email bất đồng bộ trên Java 21 Virtual Threads (ADR-007).
 * Giải phóng hoàn toàn platform threads và không làm tắc nghẽn RabbitMQ consumer.
 */
@Configuration
@EnableAsync
public class AsyncMailConfig {

    public static final String MAIL_TASK_EXECUTOR = "mailTaskExecutor";

    @Bean(name = MAIL_TASK_EXECUTOR)
    public Executor mailTaskExecutor() {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("notif-mail-");
        executor.setVirtualThreads(true);
        return executor;
    }
}
