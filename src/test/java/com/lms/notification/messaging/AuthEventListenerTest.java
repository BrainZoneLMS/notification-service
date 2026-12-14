package com.lms.notification.messaging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.lms.common.event.DomainEventEnvelope;
import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.repository.EmailLogRepository;
import com.lms.notification.service.EmailDispatchService;
import com.lms.notification.service.TemplateRenderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit Test cho AuthEventListener - Kiểm tra trích xuất OTP từ auth-service.
 */
@ExtendWith(MockitoExtension.class)
class AuthEventListenerTest {

    @Mock
    private IdempotencyHandler idempotencyHandler;

    @Mock
    private TemplateRenderService templateRenderService;

    @Mock
    private EmailDispatchService emailDispatchService;

    @Mock
    private EmailLogRepository emailLogRepository;

    @InjectMocks
    private AuthEventListener authEventListener;

    private UUID eventId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        eventId = UUID.randomUUID();
        userId = UUID.randomUUID();
    }

    @Test
    @DisplayName("Trích xuất thành công mã 'otp' từ payload của auth-service trong sự kiện PASSWORD_RESET_REQUESTED")
    void handlePasswordResetRequested_WithOtpKeyFromAuthService() {
        String testOtp = "729401";
        String testEmail = "student.test@lms.com";

        // Payload khớp 1-1 với outboxEventPublisher.enqueue từ auth-service
        Map<String, Object> payload = Map.of(
                "userId", userId.toString(),
                "email", testEmail,
                "otp", testOtp
        );

        DomainEventEnvelope<Map<String, Object>> envelope = new DomainEventEnvelope<>(
                eventId,
                "PASSWORD_RESET_REQUESTED",
                Instant.now(),
                "auth-service",
                "1.0",
                "corr-123",
                userId.toString(),
                payload
        );

        when(idempotencyHandler.isAlreadyConsumed(eventId)).thenReturn(false);
        when(templateRenderService.renderSubject(eq("PASSWORD_RESET_EMAIL"), anyMap()))
                .thenReturn("Mã OTP đặt lại mật khẩu");
        when(templateRenderService.renderBody(eq("PASSWORD_RESET_EMAIL"), anyMap()))
                .thenReturn("<p>OTP: " + testOtp + "</p>");

        EmailLog savedLog = EmailLog.builder()
                .emailLogId(UUID.randomUUID())
                .recipientEmail(testEmail)
                .build();
        when(emailLogRepository.save(any(EmailLog.class))).thenReturn(savedLog);

        // Kích hoạt xử lý đồng thời thu thập log để kiểm tra không lộ OTP plaintext
        Logger logger = (Logger) LoggerFactory.getLogger(AuthEventListener.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        listAppender.start();
        logger.addAppender(listAppender);

        try {
            authEventListener.process(envelope);
        } finally {
            logger.detachAppender(listAppender);
            listAppender.stop();
        }

        // Bảo mật: không được ghi mã OTP plaintext vào log
        assertThat(listAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(msg -> msg.contains(testOtp));

        // Kiểm tra biến truyền vào templateRenderService
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> varCaptor = ArgumentCaptor.forClass(Map.class);
        verify(templateRenderService).renderBody(eq("PASSWORD_RESET_EMAIL"), varCaptor.capture());

        Map<String, Object> capturedVars = varCaptor.getValue();
        assertThat(capturedVars.get("otp")).isEqualTo(testOtp);
        assertThat(capturedVars.get("otpCode")).isEqualTo(testOtp);
        assertThat(capturedVars.get("resetToken")).isEqualTo(testOtp);
        assertThat(capturedVars.get("fullName")).isEqualTo("Người dùng");

        // Kiểm tra lưu EmailLog và dispatch email
        verify(emailLogRepository).save(any(EmailLog.class));
        verify(emailDispatchService).dispatchAfterCommit(eq(savedLog.getEmailLogId()), eq(testEmail), anyString(), anyString());
        verify(idempotencyHandler).markAsConsumed(eq(eventId), eq("PASSWORD_RESET_REQUESTED"), eq("auth-service"), eq("corr-123"));
    }

    @Test
    @DisplayName("Xử lý thành công sự kiện OTP_SENT cho REGISTER và gửi email qua OTP_VERIFICATION_EMAIL")
    void handleOtpSent_RegisterOtp() {
        String testOtp = "433478";
        String testEmail = "student@brainzone.vn";

        Map<String, Object> payload = Map.of(
                "email", testEmail,
                "otp", testOtp,
                "otpType", "REGISTER",
                "expiresInMinutes", 15
        );

        DomainEventEnvelope<Map<String, Object>> envelope = new DomainEventEnvelope<>(
                eventId,
                "OTP_SENT",
                Instant.now(),
                "auth-service",
                "1.0",
                "corr-otp-register",
                userId.toString(),
                payload
        );

        when(idempotencyHandler.isAlreadyConsumed(eventId)).thenReturn(false);
        when(templateRenderService.renderSubject(eq("OTP_VERIFICATION_EMAIL"), anyMap()))
                .thenReturn("Mã OTP xác thực đăng ký tài khoản BrainZone LMS");
        when(templateRenderService.renderBody(eq("OTP_VERIFICATION_EMAIL"), anyMap()))
                .thenReturn("<p>OTP: " + testOtp + "</p>");

        EmailLog savedLog = EmailLog.builder()
                .emailLogId(UUID.randomUUID())
                .recipientEmail(testEmail)
                .build();
        when(emailLogRepository.save(any(EmailLog.class))).thenReturn(savedLog);

        Logger logger = (Logger) LoggerFactory.getLogger(AuthEventListener.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        listAppender.start();
        logger.addAppender(listAppender);

        try {
            authEventListener.process(envelope);
        } finally {
            logger.detachAppender(listAppender);
            listAppender.stop();
        }

        assertThat(listAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(msg -> msg.contains(testOtp));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> varCaptor = ArgumentCaptor.forClass(Map.class);
        verify(templateRenderService).renderBody(eq("OTP_VERIFICATION_EMAIL"), varCaptor.capture());

        Map<String, Object> capturedVars = varCaptor.getValue();
        assertThat(capturedVars.get("otp")).isEqualTo(testOtp);
        assertThat(capturedVars.get("otpCode")).isEqualTo(testOtp);
        assertThat(capturedVars.get("otpTitle")).isEqualTo("XÁC THỰC TÀI KHOẢN ĐĂNG KÝ");
        assertThat(capturedVars.get("expiresInMinutes")).isEqualTo(15);

        verify(emailLogRepository).save(any(EmailLog.class));
        verify(emailDispatchService).dispatchAfterCommit(eq(savedLog.getEmailLogId()), eq(testEmail), anyString(), anyString());
        verify(idempotencyHandler).markAsConsumed(eq(eventId), eq("OTP_SENT"), eq("auth-service"), eq("corr-otp-register"));
    }

    @Test
    @DisplayName("Sự kiện OTP_SENT với otpType=PASSWORD_RESET ánh xạ về template PASSWORD_RESET_EMAIL")
    void handleOtpSent_PasswordResetRoutesToPasswordResetTemplate() {
        String testOtp = "991122";
        String testEmail = "reset@brainzone.vn";

        Map<String, Object> payload = Map.of(
                "email", testEmail,
                "otp", testOtp,
                "otpType", "PASSWORD_RESET",
                "expiresInMinutes", 15
        );

        DomainEventEnvelope<Map<String, Object>> envelope = new DomainEventEnvelope<>(
                eventId,
                "OTP_SENT",
                Instant.now(),
                "auth-service",
                "1.0",
                "corr-otp-reset",
                userId.toString(),
                payload
        );

        when(idempotencyHandler.isAlreadyConsumed(eventId)).thenReturn(false);
        when(templateRenderService.renderSubject(eq("PASSWORD_RESET_EMAIL"), anyMap()))
                .thenReturn("Mã OTP / Yêu cầu đặt lại mật khẩu tài khoản LMS");
        when(templateRenderService.renderBody(eq("PASSWORD_RESET_EMAIL"), anyMap()))
                .thenReturn("<p>Reset OTP</p>");
        when(emailLogRepository.save(any(EmailLog.class))).thenReturn(EmailLog.builder()
                .emailLogId(UUID.randomUUID())
                .recipientEmail(testEmail)
                .build());

        authEventListener.process(envelope);

        verify(templateRenderService).renderBody(eq("PASSWORD_RESET_EMAIL"), anyMap());
        verify(emailDispatchService).dispatchAfterCommit(any(), eq(testEmail), anyString(), anyString());
        verify(idempotencyHandler).markAsConsumed(eq(eventId), eq("OTP_SENT"), eq("auth-service"), eq("corr-otp-reset"));
    }
}
