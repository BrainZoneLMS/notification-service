package com.lms.notification.messaging;

import com.lms.common.event.DomainEventEnvelope;
import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.model.enums.EmailStatus;
import com.lms.notification.model.enums.NotificationType;
import com.lms.notification.repository.EmailLogRepository;
import com.lms.notification.service.EmailDispatchService;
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
 * Listener tiêu thụ các sự kiện miền từ Community & Engagement Service (community.#).
 * Xử lý: QA_QUESTION_POSTED, QA_ANSWER_POSTED, COURSE_REVIEWED, ANNOUNCEMENT_POSTED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommunityEventListener {

    private final IdempotencyHandler idempotencyHandler;
    private final NotificationService notificationService;
    private final TemplateRenderService templateRenderService;
    private final EmailDispatchService emailDispatchService;
    private final EmailLogRepository emailLogRepository;

    @Transactional
    public void process(DomainEventEnvelope<Map<String, Object>> envelope) {
        UUID eventId = envelope.eventId();
        String eventType = envelope.eventType();

        if (idempotencyHandler.isAlreadyConsumed(eventId)) {
            log.debug("[CommunityEventListener] Sự kiện [{}] đã được xử lý trước đó. Bỏ qua.", eventId);
            return;
        }

        Map<String, Object> payload = envelope.payload() != null ? new HashMap<>(envelope.payload()) : new HashMap<>();
        log.info("[CommunityEventListener] Xử lý sự kiện [{}] (ID: {})", eventType, eventId);

        switch (eventType) {
            case "QA_QUESTION_POSTED" -> handleQuestionPosted(envelope, payload);
            case "QA_ANSWER_POSTED" -> handleAnswerPosted(envelope, payload);
            case "COURSE_REVIEWED" -> handleCourseReviewed(envelope, payload);
            case "ANNOUNCEMENT_POSTED" -> handleAnnouncementPosted(envelope, payload);
            default -> log.warn("[CommunityEventListener] Không hỗ trợ loại sự kiện: {}", eventType);
        }

        idempotencyHandler.markAsConsumed(eventId, eventType, envelope.producer(), envelope.correlationId());
    }

    /**
     * Kịch bản UC-STU-05: Học viên đặt câu hỏi -> thông báo In-app cho giảng viên phụ trách.
     */
    private void handleQuestionPosted(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID instructorId = EventPayloadHelper.getUuid(payload, "instructorId");
        String courseId = EventPayloadHelper.getString(payload, "courseId");
        String threadId = EventPayloadHelper.getString(payload, "threadId");

        // Chuẩn hóa biến cho template
        if (!payload.containsKey("authorName") && payload.containsKey("studentName")) {
            payload.put("authorName", payload.get("studentName"));
        }
        if (!payload.containsKey("questionTitle") && payload.containsKey("title")) {
            payload.put("questionTitle", payload.get("title"));
        }
        if (!payload.containsKey("lessonTitle")) {
            payload.put("lessonTitle", "Bài học");
        }

        if (instructorId != null) {
            String inAppBody = templateRenderService.renderBody("QUESTION_CREATED_INAPP", payload);
            notificationService.createInAppNotification(
                    instructorId,
                    NotificationType.COMMUNITY,
                    "Câu hỏi thảo luận mới",
                    inAppBody,
                    Map.of("courseId", courseId, "threadId", threadId)
            );
        }
    }

    /**
     * Kịch bản UC-STU-05: Có câu trả lời mới -> thông báo In-app cho người đặt câu hỏi.
     */
    private void handleAnswerPosted(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID questionAuthorId = EventPayloadHelper.getUuid(payload, "questionAuthorId");
        String courseId = EventPayloadHelper.getString(payload, "courseId");
        String threadId = EventPayloadHelper.getString(payload, "threadId");

        if (!payload.containsKey("authorName") && payload.containsKey("responderName")) {
            payload.put("authorName", payload.get("responderName"));
        }

        if (questionAuthorId != null) {
            String inAppBody = templateRenderService.renderBody("ANSWER_POSTED_INAPP", payload);
            notificationService.createInAppNotification(
                    questionAuthorId,
                    NotificationType.COMMUNITY,
                    "Phản hồi thảo luận mới",
                    inAppBody,
                    Map.of("courseId", courseId, "threadId", threadId)
            );
        }
    }

    /**
     * Kịch bản UC-STU-06: Đánh giá khóa học -> thông báo In-app cho giảng viên.
     */
    private void handleCourseReviewed(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID instructorId = EventPayloadHelper.getUuid(payload, "instructorId");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (instructorId != null) {
            String inAppBody = templateRenderService.renderBody("REVIEW_POSTED_INAPP", payload);
            notificationService.createInAppNotification(
                    instructorId,
                    NotificationType.COMMUNITY,
                    "Đánh giá khóa học mới",
                    inAppBody,
                    Map.of("courseId", courseId)
            );
        }
    }

    /**
     * Kịch bản UC-INS-09: Giảng viên đăng bản tin thông báo -> In-app và Email cho học viên.
     */
    private void handleAnnouncementPosted(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID studentId = EventPayloadHelper.getUuid(payload, "studentId");
        String studentEmail = EventPayloadHelper.getString(payload, "studentEmail");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (!payload.containsKey("content") && payload.containsKey("contentSnippet")) {
            payload.put("content", payload.get("contentSnippet"));
        }

        if (studentId != null) {
            String inAppBody = templateRenderService.renderBody("ANNOUNCEMENT_POSTED_INAPP", payload);
            notificationService.createInAppNotification(
                    studentId,
                    NotificationType.COMMUNITY,
                    "Bản tin thông báo khóa học",
                    inAppBody,
                    Map.of("courseId", courseId)
            );
        }

        if (!studentEmail.isBlank()) {
            String subject = templateRenderService.renderSubject("ANNOUNCEMENT_POSTED_EMAIL", payload);
            String bodyHtml = templateRenderService.renderBody("ANNOUNCEMENT_POSTED_EMAIL", payload);

            EmailLog emailLog = EmailLog.builder()
                    .recipientEmail(studentEmail)
                    .recipientUserId(studentId)
                    .templateCode("ANNOUNCEMENT_POSTED_EMAIL")
                    .subject(subject)
                    .bodyHtml(bodyHtml)
                    .status(EmailStatus.PENDING)
                    .eventId(envelope.eventId())
                    .build();
            emailLog = emailLogRepository.save(emailLog);

            emailDispatchService.dispatchAfterCommit(emailLog.getEmailLogId(), studentEmail, subject, bodyHtml);
        }
    }
}
