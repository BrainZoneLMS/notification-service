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
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Listener tiêu thụ các sự kiện miền từ Auth & Identity Service (auth.#).
 * Các sự kiện bao gồm: USER_REGISTERED, PASSWORD_RESET_REQUESTED, OTP_SENT.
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
            case "OTP_SENT", "AUTH_OTP_SENT", "OTP_REQUESTED", "OTP_GENERATED" -> handleOtpSent(envelope, payload);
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
        dispatchOtpEmail(envelope, payload, "PASSWORD_RESET_EMAIL", "PASSWORD_RESET");
    }

    /**
     * Kịch bản UC-GUEST-03 / UC-GUEST-04 / UC-COM-01 (MFA): Gửi mã OTP qua email khi auth-service phát sự kiện OTP_SENT.
     */
    private void handleOtpSent(DomainEventEnvelope<Map<String, Object>> envelope, Map<String, Object> payload) {
        String otpType = EventPayloadHelper.getString(payload, "otpType").toUpperCase(Locale.ROOT);
        String templateCode = "PASSWORD_RESET".equals(otpType) ? "PASSWORD_RESET_EMAIL" : "OTP_VERIFICATION_EMAIL";
        dispatchOtpEmail(envelope, payload, templateCode, otpType);
    }

    private void dispatchOtpEmail(
            DomainEventEnvelope<Map<String, Object>> envelope,
            Map<String, Object> payload,
            String templateCode,
            String otpType) {
        String email = EventPayloadHelper.getString(payload, "email");
        UUID userId = EventPayloadHelper.getUuid(payload, "userId");

        if (email.isBlank()) {
            log.warn("Sự kiện {} thiếu thông tin email. Bỏ qua.", envelope.eventType());
            return;
        }

        String otp = extractOtpCode(payload);
        if (otp.isBlank()) {
            log.warn("Sự kiện {} không tìm thấy mã OTP trong payload (keys: otp, otpCode, resetToken). Bỏ qua gửi email.",
                    envelope.eventType());
            return;
        }

        Map<String, Object> templateVariables = new HashMap<>(payload);
        templateVariables.put("otp", otp);
        templateVariables.put("otpCode", otp);
        templateVariables.put("resetToken", otp);

        String fullName = EventPayloadHelper.getString(payload, "fullName");
        if (fullName.isBlank()) {
            templateVariables.put("fullName", "Người dùng");
        }

        applyOtpContextMetadata(templateVariables, otpType);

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

        log.info("[AuthEventListener] Đã tạo EmailLog [{}] cho sự kiện [{}] (type={}) tới email [{}]",
                emailLog.getEmailLogId(), envelope.eventType(), otpType, email);
        emailDispatchService.dispatchAfterCommit(emailLog.getEmailLogId(), email, subject, bodyHtml);
    }

    private String extractOtpCode(Map<String, Object> payload) {
        String otp = EventPayloadHelper.getString(payload, "otp");
        if (otp.isBlank()) {
            otp = EventPayloadHelper.getString(payload, "otpCode");
        }
        if (otp.isBlank()) {
            otp = EventPayloadHelper.getString(payload, "resetToken");
        }
        return otp;
    }

    private void applyOtpContextMetadata(Map<String, Object> templateVariables, String otpType) {
        switch (otpType) {
            case "REGISTER" -> {
                templateVariables.putIfAbsent("otpSubject", "Mã OTP xác thực đăng ký tài khoản BrainZone LMS");
                templateVariables.putIfAbsent("otpTitle", "XÁC THỰC TÀI KHOẢN ĐĂNG KÝ");
                templateVariables.putIfAbsent("otpDescription",
                        "Cảm ơn bạn đã đăng ký tài khoản tại BrainZone LMS. Vui lòng nhập mã OTP bên dưới để kích hoạt tài khoản.");
            }
            case "LOGIN_MFA" -> {
                templateVariables.putIfAbsent("otpSubject", "Mã OTP xác thực đăng nhập BrainZone LMS");
                templateVariables.putIfAbsent("otpTitle", "XÁC THỰC ĐĂNG NHẬP HAI LỚP");
                templateVariables.putIfAbsent("otpDescription",
                        "Hệ thống ghi nhận yêu cầu đăng nhập vào tài khoản của bạn. Vui lòng nhập mã OTP bên dưới để tiếp tục.");
            }
            default -> {
                templateVariables.putIfAbsent("otpSubject", "Mã xác thực OTP tài khoản BrainZone LMS");
                templateVariables.putIfAbsent("otpTitle", "MÃ XÁC THỰC OTP");
                templateVariables.putIfAbsent("otpDescription",
                        "Vui lòng sử dụng mã OTP bên dưới để hoàn tất xác thực yêu cầu của bạn.");
            }
        }
    }
}
