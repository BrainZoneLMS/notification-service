package com.lms.notification.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO chứa tham số phân trang và bộ lọc danh sách thông báo in-app.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Yêu cầu lọc danh sách thông báo cá nhân")
public class NotificationFilterRequest {

    @Min(value = 0, message = "Chỉ số trang (page) phải từ 0 trở lên")
    @Builder.Default
    @Schema(description = "Số thứ tự trang (0-based) phục vụ lazy load / infinite scroll", defaultValue = "0", example = "0")
    private int page = 0;

    @Min(value = 1, message = "Kích thước trang (size) tối thiểu là 1")
    @Max(value = 100, message = "Kích thước trang (size) tối đa là 100")
    @Builder.Default
    @Schema(description = "Số bản ghi mỗi lượt tải (lazy load batch size)", defaultValue = "20", example = "20")
    private int size = 20;

    @Schema(description = "Lọc theo trạng thái đọc (true: đã đọc, false: chưa đọc, null: tất cả)", example = "false")
    private Boolean isRead;

    @Schema(description = "Lọc theo danh mục: SYSTEM, COURSE, ENROLLMENT, ASSESSMENT, COMMUNITY", example = "ENROLLMENT")
    private String type;

    @Builder.Default
    @Schema(description = "Tiêu chí sắp xếp", defaultValue = "createdAt,desc", example = "createdAt,desc")
    private String sort = "createdAt,desc";
}
