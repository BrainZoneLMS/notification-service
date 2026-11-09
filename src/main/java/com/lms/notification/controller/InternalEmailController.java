package com.lms.notification.controller;

import com.lms.common.dto.api.ApiResponse;
import com.lms.notification.model.dto.request.SendOtpEmailRequest;
import com.lms.notification.model.dto.response.SendEmailResponse;
import com.lms.notification.service.EmailDispatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller nội bộ tiếp nhận yêu cầu gửi email từ các microservices khác (/internal/**).
 * Chỉ cho phép gọi trong mạng nội bộ Docker lms-app-net, được API Gateway bảo vệ khỏi Internet.
 */
@Slf4j
@RestController
@RequestMapping("/internal/notifications/email")
@RequiredArgsConstructor
@Tag(name = "Internal Email APIs", description = "Các API gửi email giao dịch trực tiếp cho các dịch vụ nội bộ")
public class InternalEmailController {

    private final EmailDispatchService emailDispatchService;

    @PostMapping("/otp")
    @Operation(summary = "Gửi mã OTP qua email",
               description = "Tiếp nhận mã OTP từ Auth Service hoặc các dịch vụ nội bộ và phát tán qua SMTP bất đồng bộ")
    public ResponseEntity<ApiResponse<SendEmailResponse>> sendOtpEmail(
            @Valid @RequestBody SendOtpEmailRequest request
    ) {
        log.info("[InternalEmailController] Nhận yêu cầu gửi OTP tới: [{}]", request.getEmail());
        SendEmailResponse response = emailDispatchService.sendOtpEmail(request);
        return ResponseEntity.ok(ApiResponse.ok("Tiếp nhận yêu cầu gửi OTP thành công", response));
    }
}
