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
 * Listener tiêu thụ các sự kiện miền từ Enrollment & Progress Service (enrollment.#).
 * Xử lý: ENROLLMENT_CREATED, COURSE_COMPLETED, CERTIFICATE_ISSUED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EnrollmentEventListener {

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
            log.debug("[EnrollmentEventListener] Sự kiện [{}] đã được xử lý trước đó. Bỏ qua.", eventId);
            return;
        }

        Map<String, Object> payload = envelope.payload() != null ? new HashMap<>(envelope.payload()) : new HashMap<>();
        log.info("[EnrollmentEventListener] Xử lý sự kiện [{}] (ID: {})", eventType, eventId);

        switch (eventType) {
            case "ENROLLMENT_CREATED" -> handleEnrollmentCreated(envelope, payload);
            case "COURSE_COMPLETED" -> handleCourseCompleted(envelope, payload);
            case "CERTIFICATE_ISSUED" -> handleCertificateIssued(envelope, payload);
            default -> log.warn("[EnrollmentEventListener] Không hỗ trợ loại sự kiện: {}", eventType);
        }

        idempotencyHandler.markAsConsumed(eventId, eventType, envelope.producer(), envelope.correlationId());
    }

    /**
     * Kịch bản UC-STU-01: Ghi danh khóa học -> thông báo In-app và gửi email biên nhận.
     */
    private void handleEnrollmentCreated(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID studentId = EventPayloadHelper.getUuid(payload, "studentId");
        String studentEmail = EventPayloadHelper.getString(payload, "studentEmail");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (studentId != null) {
            String inAppBody = templateRenderService.renderBody("ENROLLMENT_CREATED_INAPP", payload);
            notificationService.createInAppNotification(studentId, NotificationType.ENROLLMENT,
                    "Ghi danh khóa học thành công", inAppBody,
                    Map.of("courseId", courseId, "url", "/learning/courses/" + courseId));
        }

        if (!studentEmail.isBlank()) {
            dispatchEmail(envelope.eventId(), studentId, studentEmail, "ENROLLMENT_CREATED_EMAIL", payload);
        }
    }

    /**
     * Kịch bản UC-STU-10: Hoàn thành 100% bài học -> thông báo In-app chúc mừng.
     */
    private void handleCourseCompleted(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID studentId = EventPayloadHelper.getUuid(payload, "studentId");
        String courseId = EventPayloadHelper.getString(payload, "courseId");

        if (studentId != null) {
            String inAppBody = templateRenderService.renderBody("COURSE_COMPLETED_INAPP", payload);
            notificationService.createInAppNotification(studentId, NotificationType.ENROLLMENT,
                    "Chúc mừng hoàn thành khóa học!", inAppBody,
                    Map.of("courseId", courseId));
        }
    }

    /**
     * Kịch bản UC-STU-10: Cấp chứng chỉ tốt nghiệp -> thông báo In-app và email đính kèm URL.
     */
    private void handleCertificateIssued(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        UUID studentId = EventPayloadHelper.getUuid(payload, "studentId");
        String studentEmail = EventPayloadHelper.getString(payload, "studentEmail");
        String courseId = EventPayloadHelper.getString(payload, "courseId");
        String certificateUuid = EventPayloadHelper.getString(payload, "certificateUuid");
        String downloadUrl = EventPayloadHelper.getString(payload, "downloadUrl");

        // Đảm bảo có certificateCode trong payload phục vụ template
        if (!payload.containsKey("certificateCode") && !certificateUuid.isBlank()) {
            payload.put("certificateCode", certificateUuid);
        }

        if (studentId != null) {
            String inAppBody = templateRenderService.renderBody("CERTIFICATE_ISSUED_INAPP", payload);
            notificationService.createInAppNotification(studentId, NotificationType.ENROLLMENT,
                    "Chứng chỉ khóa học đã sẵn sàng!", inAppBody,
                    Map.of("courseId", courseId, "certificateUuid", certificateUuid, "downloadUrl", downloadUrl));
        }

        if (!studentEmail.isBlank()) {
            dispatchEmail(envelope.eventId(), studentId, studentEmail, "CERTIFICATE_ISSUED_EMAIL", payload);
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
