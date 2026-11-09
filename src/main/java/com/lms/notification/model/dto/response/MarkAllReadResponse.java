package com.lms.notification.model.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO phản hồi kết quả đánh dấu toàn bộ thông báo là đã đọc.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Kết quả đánh dấu đã đọc toàn bộ thông báo")
public class MarkAllReadResponse {

    @Schema(description = "Số lượng thông báo đã được cập nhật thành công", example = "5")
    private int updatedCount;

    @Schema(description = "Mốc thời gian hoàn tất thao tác", example = "2026-09-16T10:22:15Z")
    private Instant markedAt;
}
