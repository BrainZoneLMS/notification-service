package com.lms.notification.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO yêu cầu gửi mã OTP qua email cho các dịch vụ nội bộ (Internal API).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Yêu cầu gửi email chứa mã OTP qua API nội bộ")
public class SendOtpEmailRequest {

    @NotBlank(message = "Địa chỉ email không được để trống")
    @Email(message = "Địa chỉ email không đúng định dạng RFC 5322")
    @Schema(description = "Địa chỉ email người nhận", example = "student@example.com")
    private String email;

    @Schema(description = "Họ và tên người nhận", example = "Nguyễn Văn A")
    private String fullName;

    @NotBlank(message = "Mã OTP không được để trống")
    @Schema(description = "Mã OTP xác thực", example = "849201")
    private String otpCode;

    @Builder.Default
    @Schema(description = "Thời gian hết hạn của mã OTP (phút)", example = "15", defaultValue = "15")
    private int expirationMinutes = 15;

    @Builder.Default
    @Schema(description = "Mục đích gửi OTP (PASSWORD_RESET, VERIFY_ACCOUNT)", example = "PASSWORD_RESET", defaultValue = "PASSWORD_RESET")
    private String purpose = "PASSWORD_RESET";
}
