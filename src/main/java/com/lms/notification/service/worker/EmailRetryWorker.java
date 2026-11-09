package com.lms.notification.service.worker;

import com.lms.notification.service.EmailDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled Worker định kỳ quét và thử gửi lại các email thất bại (Edge Case 3).
 * Mặc định chạy mỗi 5 phút một lần để xử lý các sự cố gián đoạn mạng SMTP tạm thời.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailRetryWorker {

    private final EmailDispatchService emailDispatchService;

    @Scheduled(cron = "${lms.notification.worker.email-retry-cron:0 */5 * * * *}")
    public void executeEmailRetry() {
        log.debug("[EmailRetryWorker] Bắt đầu tác vụ quét email FAILED cần gửi lại...");
        try {
            emailDispatchService.retryFailedEmails();
        } catch (Exception ex) {
            log.error("[EmailRetryWorker] Gặp sự cố khi thực thi gửi lại email: {}", ex.getMessage(), ex);
        }
    }
}
