package com.lms.notification.service;

import java.util.Map;

/**
 * Service biên dịch động mẫu thông báo Thymeleaf (In-App Text & HTML Email).
 */
public interface TemplateRenderService {

    /**
     * Dựng tiêu đề thông báo / email từ mẫu template tương ứng với biến ngữ cảnh.
     *
     * @param templateCode mã template trong CSDL (ví dụ: 'CERTIFICATE_ISSUED_EMAIL')
     * @param variables danh sách biến ngữ cảnh trích xuất từ payload sự kiện
     * @return tiêu đề sau khi đã thay thế các biến động
     */
    String renderSubject(String templateCode, Map<String, Object> variables);

    /**
     * Dựng nội dung thông báo / toàn văn HTML email từ mẫu template.
     *
     * @param templateCode mã template trong CSDL (ví dụ: 'ENROLLMENT_CREATED_INAPP')
     * @param variables danh sách biến ngữ cảnh trích xuất từ payload sự kiện
     * @return nội dung hiển thị hoặc mã HTML hoàn chỉnh
     */
    String renderBody(String templateCode, Map<String, Object> variables);
}
