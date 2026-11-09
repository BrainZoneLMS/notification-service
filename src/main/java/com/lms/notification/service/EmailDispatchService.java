package com.lms.notification.service;

import com.lms.notification.model.dto.request.SendOtpEmailRequest;
import com.lms.notification.model.dto.response.SendEmailResponse;

import java.util.UUID;

/**
 * Service phát tán email giao dịch bất đồng bộ qua máy chủ SMTP ngoại vi.
 * Vận hành hoàn toàn trên Project Loom Virtual Threads (ADR-007).
 */
public interface EmailDispatchService {

    /**
     * Gửi email bất đồng bộ trên Virtual Thread và cập nhật nhật ký email_logs.
     *
     * @param emailLogId ID bản ghi nhật ký trong CSDL
     * @param recipientEmail địa chỉ email người nhận (RFC 5322)
     * @param subject tiêu đề email đã render
     * @param bodyHtml toàn văn mã HTML email đã render
     */
    void sendEmailAsync(UUID emailLogId, String recipientEmail, String subject, String bodyHtml);

    /**
     * Kích hoạt gửi email sau khi transaction hiện tại đã commit thành công.
     * Đảm bảo bản ghi email_logs đã được lưu vào CSDL trước khi luồng ảo truy vấn.
     */
    void dispatchAfterCommit(UUID emailLogId, String recipientEmail, String subject, String bodyHtml);

    /**
     * Tiếp nhận yêu cầu gửi mã OTP từ các dịch vụ nội bộ (Internal API),
     * lưu nhật ký email_logs và kích hoạt gửi email qua Virtual Thread.
     *
     * @param request thông tin email, OTP và mục đích gửi
     * @return DTO xác nhận trạng thái tiếp nhận
     */
    SendEmailResponse sendOtpEmail(SendOtpEmailRequest request);

    /**
     * Quét và thử gửi lại các email có trạng thái FAILED với số lần retry < 3.
     */
    void retryFailedEmails();
}
