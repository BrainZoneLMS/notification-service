package com.lms.notification.messaging;

import com.lms.common.event.DomainEventEnvelope;
import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.model.enums.EmailStatus;
import com.lms.notification.repository.EmailLogRepository;
import com.lms.notification.service.EmailDispatchService;
import com.lms.notification.service.TemplateRenderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Listener tiêu thụ các sự kiện miền từ Auth & Identity Service (auth.#).
 * Các sự kiện bao gồm: USER_REGISTERED, PASSWORD_RESET_REQUESTED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthEventListener {

    private final IdempotencyHandler idempotencyHandler;
    private final TemplateRenderService templateRenderService;
    private final EmailDispatchService emailDispatchService;
    private final EmailLogRepository emailLogRepository;

    /**
     * Tiếp nhận và xử lý sự kiện thuộc Auth domain.
     */
    @Transactional
    public void process(DomainEventEnvelope<Map<String, Object>> envelope) {
        UUID eventId = envelope.eventId();
        String eventType = envelope.eventType();

        if (idempotencyHandler.isAlreadyConsumed(eventId)) {
            log.debug("[AuthEventListener] Sự kiện [{}] đã được xử lý trước đó. Bỏ qua.", eventId);
            return;
        }

        Map<String, Object> payload = envelope.payload() != null ? new HashMap<>(envelope.payload()) : new HashMap<>();
        log.info("[AuthEventListener] Xử lý sự kiện [{}] (ID: {})", eventType, eventId);

        switch (eventType) {
            case "USER_REGISTERED" -> handleUserRegistered(envelope, payload);
            case "PASSWORD_RESET_REQUESTED" -> handlePasswordResetRequested(envelope, payload);
            default -> log.warn("[AuthEventListener] Không hỗ trợ loại sự kiện: {}", eventType);
        }

        idempotencyHandler.markAsConsumed(eventId, eventType, envelope.producer(), envelope.correlationId());
    }

    /**
     * Kịch bản UC-GUEST-03: Gửi email chào mừng và xác nhận tài khoản.
     */
    private void handleUserRegistered(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        String templateCode = "USER_REGISTERED_EMAIL";
        String email = EventPayloadHelper.getString(payload, "email");
        UUID userId = EventPayloadHelper.getUuid(payload, "userId");

        if (email.isBlank()) {
            log.warn("Sự kiện USER_REGISTERED thiếu thông tin email người nhận. Bỏ qua gửi mail.");
            return;
        }

        String subject = templateRenderService.renderSubject(templateCode, payload);
        String bodyHtml = templateRenderService.renderBody(templateCode, payload);

        EmailLog emailLog = EmailLog.builder()
                .recipientEmail(email)
                .recipientUserId(userId)
                .templateCode(templateCode)
                .subject(subject)
                .bodyHtml(bodyHtml)
                .status(EmailStatus.PENDING)
                .eventId(envelope.eventId())
                .build();
        emailLog = emailLogRepository.save(emailLog);

        // Bàn giao gửi mail cho Virtual Thread độc lập sau khi commit
        emailDispatchService.dispatchAfterCommit(emailLog.getEmailLogId(), email, subject, bodyHtml);
    }

    /**
     * Kịch bản UC-GUEST-04: Gửi email hướng dẫn đặt lại mật khẩu kèm mã OTP từ auth-service.
     */
    private void handlePasswordResetRequested(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        String templateCode = "PASSWORD_RESET_EMAIL";
        String email = EventPayloadHelper.getString(payload, "email");
        UUID userId = EventPayloadHelper.getUuid(payload, "userId");

        if (email.isBlank()) {
            log.warn("Sự kiện PASSWORD_RESET_REQUESTED thiếu thông tin email. Bỏ qua.");
            return;
        }

        // Trích xuất mã OTP hỗ trợ cả 3 key: "otp" (từ auth-service payload), "otpCode", "resetToken"
        String otp = EventPayloadHelper.getString(payload, "otp");
        if (otp.isBlank()) {
            otp = EventPayloadHelper.getString(payload, "otpCode");
        }
        if (otp.isBlank()) {
            otp = EventPayloadHelper.getString(payload, "resetToken");
        }

        if (otp.isBlank()) {
            log.warn("Sự kiện PASSWORD_RESET_REQUESTED không tìm thấy mã OTP trong payload (keys: otp, otpCode, resetToken). Bỏ qua gửi email.");
            return;
        }

        // Tạo map biến an toàn truyền vào Thymeleaf Context
        Map<String, Object> templateVariables = new HashMap<>(payload);
        templateVariables.put("otp", otp);
        templateVariables.put("otpCode", otp);
        templateVariables.put("resetToken", otp);

        String fullName = EventPayloadHelper.getString(payload, "fullName");
        if (fullName.isBlank()) {
            templateVariables.put("fullName", "Người dùng");
        }

        String subject = templateRenderService.renderSubject(templateCode, templateVariables);
        String bodyHtml = templateRenderService.renderBody(templateCode, templateVariables);

        EmailLog emailLog = EmailLog.builder()
                .recipientEmail(email)
                .recipientUserId(userId)
                .templateCode(templateCode)
                .subject(subject)
                .bodyHtml(bodyHtml)
                .status(EmailStatus.PENDING)
                .eventId(envelope.eventId())
                .build();
        emailLog = emailLogRepository.save(emailLog);

        log.info("[AuthEventListener] Đã tạo EmailLog [{}] cho yêu cầu đặt lại mật khẩu tới email [{}]", emailLog.getEmailLogId(), email);
        emailDispatchService.dispatchAfterCommit(emailLog.getEmailLogId(), email, subject, bodyHtml);
    }
}
