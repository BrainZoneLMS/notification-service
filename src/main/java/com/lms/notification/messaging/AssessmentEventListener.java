package com.lms.notification.messaging;

import com.lms.common.event.DomainEventEnvelope;
import com.lms.notification.model.enums.NotificationType;
import com.lms.notification.service.NotificationService;
import com.lms.notification.service.TemplateRenderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Listener tiêu thụ các sự kiện miền từ Assessment Service (assessment.quiz.submitted).
 * Xử lý: QUIZ_SUBMITTED (kết quả chấm thi trắc nghiệm).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssessmentEventListener {

    private final IdempotencyHandler idempotencyHandler;
    private final NotificationService notificationService;
    private final TemplateRenderService templateRenderService;

    @Transactional
    public void process(DomainEventEnvelope<Map<String, Object>> envelope) {
        UUID eventId = envelope.eventId();
        String eventType = envelope.eventType();

        if (idempotencyHandler.isAlreadyConsumed(eventId)) {
            log.debug("[AssessmentEventListener] Sự kiện [{}] đã được xử lý trước đó. Bỏ qua.", eventId);
            return;
        }

        Map<String, Object> payload = envelope.payload() != null ? new HashMap<>(envelope.payload()) : new HashMap<>();
        log.info("[AssessmentEventListener] Xử lý sự kiện [{}] (ID: {})", eventType, eventId);

        if ("QUIZ_SUBMITTED".equals(eventType)) {
            handleQuizSubmitted(envelope, payload);
        } else {
            log.warn("[AssessmentEventListener] Không hỗ trợ loại sự kiện: {}", eventType);
        }

        idempotencyHandler.markAsConsumed(eventId, eventType, envelope.producer(), envelope.correlationId());
    }

    /**
     * Kịch bản UC-STU-07: Nộp bài kiểm tra Quiz -> thông báo In-app kết quả điểm số.
     */
    private void handleQuizSubmitted(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID studentId = EventPayloadHelper.getUuid(payload, "studentId");
        String courseId = EventPayloadHelper.getString(payload, "courseId");
        String quizId = EventPayloadHelper.getString(payload, "quizId");
        String attemptId = EventPayloadHelper.getString(payload, "attemptId");

        // Bổ sung các biến mặc định cho template nếu thiếu
        if (!payload.containsKey("totalScore")) {
            payload.put("totalScore", 100);
        }
        if (!payload.containsKey("resultStatus")) {
            boolean passed = Boolean.parseBoolean(String.valueOf(payload.getOrDefault("passed", "false")));
            payload.put("resultStatus", passed ? "Đạt" : "Không đạt");
        }
        if (!payload.containsKey("quizTitle")) {
            payload.put("quizTitle", "Bài kiểm tra");
        }

        if (studentId != null) {
            String inAppBody = templateRenderService.renderBody("QUIZ_SUBMITTED_INAPP", payload);
            notificationService.createInAppNotification(
                    studentId,
                    NotificationType.ASSESSMENT,
                    "Kết quả bài kiểm tra Quiz",
                    inAppBody,
                    Map.of("courseId", courseId, "quizId", quizId, "attemptId", attemptId)
            );
        }
    }
}
