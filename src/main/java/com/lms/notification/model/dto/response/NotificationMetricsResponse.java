package com.lms.notification.model.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO phản hồi số liệu đo lường sản lượng gửi thông báo và email (phục vụ Admin Dashboard BFF).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Số liệu thống kê sản lượng thông báo và email")
public class NotificationMetricsResponse {

    @Schema(description = "Tổng số thông báo in-app đã gửi", example = "12500")
    private long totalInAppSent;

    @Schema(description = "Tổng số lượt gửi email giao dịch", example = "9800")
    private long totalEmailSent;

    @Schema(description = "Tỷ lệ gửi email thành công (%)", example = "99.2")
    private double emailSuccessRate;

    @Schema(description = "Tỷ lệ thông báo chưa đọc (%)", example = "18.5")
    private double unreadRate;

    @Schema(description = "Mốc thời gian chốt số liệu thống kê", example = "2026-09-16T10:30:00Z")
    private Instant asOf;
}
