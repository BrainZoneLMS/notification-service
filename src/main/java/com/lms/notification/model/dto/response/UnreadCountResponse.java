package com.lms.notification.model.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO phản hồi số lượng thông báo chưa đọc (phục vụ Badge Icon).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Số lượng thông báo chưa đọc của người dùng")
public class UnreadCountResponse {

    @Schema(description = "Số lượng thông báo chưa đọc", example = "5")
    private long unreadCount;
}
