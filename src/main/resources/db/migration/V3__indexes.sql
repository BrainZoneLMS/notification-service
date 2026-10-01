-- ==============================================================================
-- FLYWAY MIGRATION: V3__indexes.sql
-- DỰ ÁN: LMS Microservices Platform
-- DỊCH VỤ: Notification Service (DES-SRV-06)
-- MỤC ĐÍCH: Khởi tạo các chỉ mục tối ưu hiệu năng truy vấn và partial index
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. CHỈ MỤC BẢNG notifications
-- ------------------------------------------------------------------------------
-- Tối ưu hóa truy vấn thông báo chưa đọc và tính toán Badge Icon (< 20ms)
CREATE INDEX IF NOT EXISTS idx_notifications_user_unread 
ON notifications (user_id, is_read) 
WHERE is_deleted = false;

-- Tối ưu hóa phân trang danh sách thông báo chính (mới nhất lên đầu)
CREATE INDEX IF NOT EXISTS idx_notifications_user_created 
ON notifications (user_id, created_at DESC) 
WHERE is_deleted = false;

-- Tối ưu hóa tác vụ dọn dẹp nền định kỳ (Data Retention Purge Job)
CREATE INDEX IF NOT EXISTS idx_notifications_created_at 
ON notifications (created_at);

-- ------------------------------------------------------------------------------
-- 2. CHỈ MỤC BẢNG email_logs
-- ------------------------------------------------------------------------------
-- Tối ưu hóa tác vụ nền quét email lỗi cần gửi lại (status = 'FAILED' AND retry_count < 3)
CREATE INDEX IF NOT EXISTS idx_email_logs_status_retry 
ON email_logs (status, retry_count);

-- Tối ưu hóa tra cứu lịch sử nhận thư của học viên
CREATE INDEX IF NOT EXISTS idx_email_logs_recipient_created 
ON email_logs (recipient_email, created_at DESC);

-- Tối ưu hóa đối chiếu giữa sự kiện kích hoạt và lượt gửi email
CREATE INDEX IF NOT EXISTS idx_email_logs_event_id 
ON email_logs (event_id);
