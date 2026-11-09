package com.lms.notification.service.impl;

import com.lms.notification.model.dto.response.NotificationMetricsResponse;
import com.lms.notification.model.enums.EmailStatus;
import com.lms.notification.repository.EmailLogRepository;
import com.lms.notification.repository.NotificationRepository;
import com.lms.notification.service.NotificationMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Hiện thực Service tổng hợp số liệu đo lường thông báo và email.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationMetricsServiceImpl implements NotificationMetricsService {

    private final NotificationRepository notificationRepository;
    private final EmailLogRepository emailLogRepository;

    @Override
    @Transactional(readOnly = true)
    public NotificationMetricsResponse getMetrics() {
        long totalInAppSent = notificationRepository.count();
        long unreadInApp = notificationRepository.countByIsReadFalse();

        long totalEmailSent = emailLogRepository.count();
        long sentEmailCount = emailLogRepository.countByStatus(EmailStatus.SENT);

        double emailSuccessRate = 100.0;
        if (totalEmailSent > 0) {
            emailSuccessRate = BigDecimal.valueOf((double) sentEmailCount / totalEmailSent * 100.0)
                    .setScale(2, RoundingMode.HALF_UP)
                    .doubleValue();
        }

        double unreadRate = 0.0;
        if (totalInAppSent > 0) {
            unreadRate = BigDecimal.valueOf((double) unreadInApp / totalInAppSent * 100.0)
                    .setScale(2, RoundingMode.HALF_UP)
                    .doubleValue();
        }

        return NotificationMetricsResponse.builder()
                .totalInAppSent(totalInAppSent)
                .totalEmailSent(totalEmailSent)
                .emailSuccessRate(emailSuccessRate)
                .unreadRate(unreadRate)
                .asOf(Instant.now())
                .build();
    }
}
