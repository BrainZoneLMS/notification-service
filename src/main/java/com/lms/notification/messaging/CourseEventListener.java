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
 * Listener tiêu thụ các sự kiện miền từ Course & Content Service (course.moderation.#, course.content.updated).
 * Xử lý: COURSE_SUBMITTED, COURSE_APPROVED, COURSE_REJECTED, COURSE_SUSPENDED, COURSE_UPDATED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CourseEventListener {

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
            log.debug("[CourseEventListener] Sự kiện [{}] đã được xử lý trước đó. Bỏ qua.", eventId);
            return;
        }

        Map<String, Object> payload = envelope.payload() != null ? new HashMap<>(envelope.payload()) : new HashMap<>();
        log.info("[CourseEventListener] Xử lý sự kiện [{}] (ID: {})", eventType, eventId);

        switch (eventType) {
            case "COURSE_SUBMITTED" -> handleCourseSubmitted(envelope, payload);
            case "COURSE_APPROVED" -> handleCourseApproved(envelope, payload);
            case "COURSE_REJECTED" -> handleCourseRejected(envelope, payload);
            case "COURSE_SUSPENDED" -> handleCourseSuspended(envelope, payload);
            case "COURSE_UPDATED" -> handleCourseUpdated(envelope, payload);
            default -> log.warn("[CourseEventListener] Không hỗ trợ loại sự kiện: {}", eventType);
        }

        idempotencyHandler.markAsConsumed(eventId, eventType, envelope.producer(), envelope.correlationId());
    }

    private void handleCourseSubmitted(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID instructorId = EventPayloadHelper.getUuid(payload, "instructorId");
        String courseTitle = EventPayloadHelper.getString(payload, "courseTitle");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (instructorId != null) {
            String title = "Khóa học đã nộp phê duyệt";
            String message = "Khóa học \"" + courseTitle + "\" của bạn đã được gửi kiểm duyệt thành công. Vui lòng chờ phản hồi từ ban quản trị.";
            notificationService.createInAppNotification(instructorId, NotificationType.COURSE, title, message,
                    Map.of("courseId", courseId, "source", "course_submission"));
        }
    }

    private void handleCourseApproved(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID instructorId = EventPayloadHelper.getUuid(payload, "instructorId");
        String instructorEmail = EventPayloadHelper.getString(payload, "instructorEmail");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        // 1. Tạo thông báo In-app cho giảng viên
        if (instructorId != null) {
            String inAppBody = templateRenderService.renderBody("COURSE_APPROVED_INAPP", payload);
            notificationService.createInAppNotification(instructorId, NotificationType.COURSE,
                    "Khóa học được phê duyệt!", inAppBody, Map.of("courseId", courseId));
        }

        // 2. Gửi email chúc mừng nếu có email giảng viên
        if (!instructorEmail.isBlank()) {
            dispatchEmail(envelope.eventId(), instructorId, instructorEmail, "COURSE_APPROVED_EMAIL", payload);
        }
    }

    private void handleCourseRejected(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID instructorId = EventPayloadHelper.getUuid(payload, "instructorId");
        String instructorEmail = EventPayloadHelper.getString(payload, "instructorEmail");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (instructorId != null) {
            String inAppBody = templateRenderService.renderBody("COURSE_REJECTED_INAPP", payload);
            notificationService.createInAppNotification(instructorId, NotificationType.COURSE,
                    "Khóa học bị từ chối phê duyệt", inAppBody, Map.of("courseId", courseId));
        }

        if (!instructorEmail.isBlank()) {
            dispatchEmail(envelope.eventId(), instructorId, instructorEmail, "COURSE_REJECTED_EMAIL", payload);
        }
    }

    private void handleCourseSuspended(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID instructorId = EventPayloadHelper.getUuid(payload, "instructorId");
        String instructorEmail = EventPayloadHelper.getString(payload, "instructorEmail");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (instructorId != null) {
            String inAppBody = templateRenderService.renderBody("COURSE_SUSPENDED_INAPP", payload);
            notificationService.createInAppNotification(instructorId, NotificationType.COURSE,
                    "Cảnh báo: Khóa học bị tạm ngưng", inAppBody, Map.of("courseId", courseId));
        }

        if (!instructorEmail.isBlank()) {
            dispatchEmail(envelope.eventId(), instructorId, instructorEmail, "COURSE_SUSPENDED_EMAIL", payload);
        }
    }

    private void handleCourseUpdated(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID instructorId = EventPayloadHelper.getUuid(payload, "instructorId");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (instructorId != null) {
            String inAppBody = templateRenderService.renderBody("COURSE_UPDATED_INAPP", payload);
            notificationService.createInAppNotification(instructorId, NotificationType.COURSE,
                    "Nội dung khóa học đã được cập nhật", inAppBody, Map.of("courseId", courseId));
        }
    }

    private void dispatchEmail(UUID eventId, UUID userId, String email, String templateCode, Map<String, Object> payload) {
        String subject = templateRenderService.renderSubject(templateCode, payload);
        String bodyHtml = templateRenderService.renderBody(templateCode, payload);

        EmailLog emailLog = EmailLog.builder()
                .recipientEmail(email)
                .recipientUserId(userId)
                .templateCode(templateCode)
                .subject(subject)
                .bodyHtml(bodyHtml)
                .status(EmailStatus.PENDING)
                .eventId(eventId)
                .build();
        emailLog = emailLogRepository.save(emailLog);

        emailDispatchService.dispatchAfterCommit(emailLog.getEmailLogId(), email, subject, bodyHtml);
    }
}
