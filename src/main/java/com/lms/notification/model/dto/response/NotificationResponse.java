package com.lms.notification.model.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lms.notification.model.enums.NotificationType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * DTO phản hồi thông tin chi tiết của một thông báo trong ứng dụng (In-app Notification).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Thông tin chi tiết thông báo trong ứng dụng")
public class NotificationResponse {

    @Schema(description = "Mã định danh duy nhất của thông báo", example = "7c9e6679-7425-40de-944b-e07fc1f90ae7")
    private UUID id;

    @Schema(description = "Mã định danh người nhận", example = "987e6543-e21b-43d2-b654-426614174111")
    private UUID userId;

    @Schema(description = "Loại thông báo nghiệp vụ", example = "ENROLLMENT")
    private NotificationType type;

    @Schema(description = "Tiêu đề thông báo", example = "Ghi danh khóa học thành công")
    private String title;

    @Schema(description = "Nội dung chi tiết thông báo", example = "Bạn đã ghi danh thành công vào khóa học Microservices.")
    private String message;

    @Schema(description = "Siêu dữ liệu deep-link điều hướng", example = "{\"courseId\": \"c56a4180-65aa-42ec-a945-5fd21dec0538\"}")
    private Map<String, Object> data;

    @Schema(description = "Trạng thái đã đọc hay chưa", example = "false")
    private boolean isRead;

    @Schema(description = "Thời điểm đọc thông báo", example = "2026-09-16T10:20:05Z")
    private Instant readAt;

    @Schema(description = "Thời điểm tạo thông báo", example = "2026-09-16T10:15:30Z")
    private Instant createdAt;

    @Schema(description = "Thời điểm cập nhật trạng thái gần nhất", example = "2026-09-16T10:20:05Z")
    private Instant updatedAt;
}
