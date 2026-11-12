-- ==============================================================================
-- FLYWAY MIGRATION: V4__add_email_log_version_and_purge_indexes.sql
-- DỰ ÁN: LMS Microservices Platform
-- DỊCH VỤ: Notification Service
-- MỤC ĐÍCH: Bổ sung optimistic locking và index hỗ trợ retry batch cho email_logs
-- ==============================================================================

-- Ngăn ghi đè trạng thái retry đồng thời trên bảng email_logs giữa nhiều instance
ALTER TABLE email_logs
    ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0;

-- Tối ưu quét batch email FAILED theo thứ tự cũ nhất trước
CREATE INDEX IF NOT EXISTS idx_email_logs_failed_created
    ON email_logs (created_at)
    WHERE status = 'FAILED';
