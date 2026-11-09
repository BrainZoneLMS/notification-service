package com.lms.notification.service.worker;

import com.lms.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Scheduled Worker định kỳ dọn dẹp vật lý các bản ghi đã xóa mềm (Retention Policy - BR-NOTIF-06).
 * Mặc định chạy vào lúc 02:00 sáng mỗi ngày, xóa các thông báo đã xóa mềm vượt quá 90 ngày.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationPurgeWorker {

    private final NotificationRepository notificationRepository;

    @Value("${lms.notification.worker.retention-days:90}")
    private int retentionDays;

    @Scheduled(cron = "${lms.notification.worker.purge-cron:0 0 2 * * *}")
    @Transactional
    public void executePurge() {
        Instant threshold = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        log.info("[NotificationPurgeWorker] Bắt đầu dọn dẹp thông báo đã xóa mềm trước ngày [{}]", threshold);

        try {
            int deletedCount = notificationRepository.purgeDeletedNotificationsBefore(threshold);
            log.info("[NotificationPurgeWorker] Đã dọn dẹp thành công {} bản ghi thông báo cũ.", deletedCount);
        } catch (Exception ex) {
            log.error("[NotificationPurgeWorker] Lỗi khi thực hiện dọn dẹp dữ liệu: {}", ex.getMessage(), ex);
        }
    }
}
