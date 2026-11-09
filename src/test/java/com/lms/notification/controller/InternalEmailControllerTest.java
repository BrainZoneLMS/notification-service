package com.lms.notification.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.notification.controller.advice.GlobalExceptionHandler;
import com.lms.notification.model.dto.request.SendOtpEmailRequest;
import com.lms.notification.model.dto.response.SendEmailResponse;
import com.lms.notification.service.EmailDispatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Unit Test cho InternalEmailController.
 */
@ExtendWith(MockitoExtension.class)
class InternalEmailControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private EmailDispatchService emailDispatchService;

    @InjectMocks
    private InternalEmailController internalEmailController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(internalEmailController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /internal/notifications/email/otp thành công với payload hợp lệ")
    void sendOtpEmail_Success() throws Exception {
        UUID emailLogId = UUID.randomUUID();
        SendOtpEmailRequest request = SendOtpEmailRequest.builder()
                .email("student@example.com")
                .fullName("Nguyen Van A")
                .otpCode("123456")
                .expirationMinutes(15)
                .purpose("PASSWORD_RESET")
                .build();

        SendEmailResponse response = SendEmailResponse.builder()
                .emailLogId(emailLogId)
                .recipientEmail("student@example.com")
                .status("PENDING")
                .queuedAt(Instant.now())
                .build();

        when(emailDispatchService.sendOtpEmail(any(SendOtpEmailRequest.class))).thenReturn(response);

        mockMvc.perform(post("/internal/notifications/email/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.emailLogId").value(emailLogId.toString()))
                .andExpect(jsonPath("$.data.recipientEmail").value("student@example.com"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    @DisplayName("POST /internal/notifications/email/otp trả về 400 khi thiếu email hoặc otpCode")
    void sendOtpEmail_ValidationFailed() throws Exception {
        SendOtpEmailRequest request = SendOtpEmailRequest.builder()
                .email("") // Blank email
                .otpCode("") // Blank OTP
                .build();

        mockMvc.perform(post("/internal/notifications/email/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
