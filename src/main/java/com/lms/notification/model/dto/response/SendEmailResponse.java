package com.lms.notification.model.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * DTO phản hồi kết quả tiếp nhận yêu cầu gửi email qua Internal API.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Kết quả tiếp nhận yêu cầu gửi email")
public class SendEmailResponse {

    @Schema(description = "Mã nhật ký email trong CSDL", example = "7c9e6679-7425-40de-944b-e07fc1f90ae7")
    private UUID emailLogId;

    @Schema(description = "Địa chỉ email người nhận", example = "student@example.com")
    private String recipientEmail;

    @Schema(description = "Trạng thái tiếp nhận", example = "PENDING")
    private String status;

    @Schema(description = "Mốc thời gian tiếp nhận yêu cầu", example = "2026-11-06T19:40:00Z")
    private Instant queuedAt;
}
