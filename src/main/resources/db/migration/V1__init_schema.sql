-- ==============================================================================
-- FLYWAY MIGRATION: V1__init_schema.sql
-- DỰ ÁN: LMS Microservices Platform
-- DỊCH VỤ: Notification Service (DES-SRV-06)
-- MỤC ĐÍCH: Khởi tạo 4 bảng CSDL cốt lõi (notifications, email_logs, notification_templates, consumed_events)
-- Quy ước đặt tên: Primary Keys tuân thủ chuẩn <tên bảng_id> (<tablename_id>)
-- ==============================================================================

-- Kích hoạt extensions cần thiết cho UUID
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ------------------------------------------------------------------------------
-- 1. BẢNG notifications: Hộp thư thông báo trong ứng dụng (In-app Notification Center)
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notifications (
    notification_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    data JSONB DEFAULT '{}'::jsonb,
    is_read BOOLEAN NOT NULL DEFAULT false,
    read_at TIMESTAMPTZ NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT false,
    deleted_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_notifications_type CHECK (type IN ('SYSTEM', 'COURSE', 'ENROLLMENT', 'ASSESSMENT', 'COMMUNITY'))
);

COMMENT ON TABLE notifications IS 'Lưu trữ thông báo trong ứng dụng cá nhân (In-app Center) cho mọi vai trò';
COMMENT ON COLUMN notifications.notification_id IS 'Khóa chính định danh duy nhất của thông báo';
COMMENT ON COLUMN notifications.user_id IS 'Logical reference tới auth_db.users.user_id (Không tạo Foreign Key vật lý cross-db)';
COMMENT ON COLUMN notifications.data IS 'Payload metadata (deep link, URL, entity IDs) dạng JSONB';

-- ------------------------------------------------------------------------------
-- 2. BẢNG email_logs: Nhật ký phát tán email giao dịch tự động
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS email_logs (
    email_log_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_email VARCHAR(255) NOT NULL,
    recipient_user_id UUID NULL,
    template_code VARCHAR(100) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    body_html TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    error_message TEXT NULL,
    event_id UUID NULL,
    sent_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_email_logs_status CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT chk_email_logs_retry_count CHECK (retry_count >= 0)
);

COMMENT ON TABLE email_logs IS 'Lưu vết lịch sử gửi email giao dịch, hỗ trợ retry và kiểm toán lỗi SMTP';
COMMENT ON COLUMN email_logs.email_log_id IS 'Khóa chính định danh duy nhất của lượt gửi email';
COMMENT ON COLUMN email_logs.recipient_user_id IS 'Logical reference tới auth_db.users.user_id (Không tạo Foreign Key vật lý cross-db)';
COMMENT ON COLUMN email_logs.template_code IS 'Logical reference tới notification_templates.code';
COMMENT ON COLUMN email_logs.event_id IS 'Logical reference tới consumed_events.consumed_event_id';

-- ------------------------------------------------------------------------------
-- 3. BẢNG notification_templates: Danh mục mẫu nội dung đa kênh (Thymeleaf)
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notification_templates (
    notification_template_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    channel VARCHAR(20) NOT NULL,
    subject_template VARCHAR(255) NULL,
    body_template TEXT NOT NULL,
    description TEXT NULL,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_templates_channel CHECK (channel IN ('IN_APP', 'EMAIL'))
);

COMMENT ON TABLE notification_templates IS 'Quản lý mẫu nội dung thông báo đa kênh chứa cú pháp biến động Thymeleaf';
COMMENT ON COLUMN notification_templates.notification_template_id IS 'Khóa chính định danh duy nhất của template';

-- ------------------------------------------------------------------------------
-- 4. BẢNG consumed_events: Chốt chặn Idempotent Consumer (ADR-001)
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS consumed_events (
    consumed_event_id UUID PRIMARY KEY,
    event_type VARCHAR(100) NOT NULL,
    producer VARCHAR(50) NOT NULL,
    correlation_id VARCHAR(100) NULL,
    consumed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE consumed_events IS 'Bảng chốt chặn kiểm tra tính Idempotency của các Domain Events tiêu thụ từ RabbitMQ';
COMMENT ON COLUMN consumed_events.consumed_event_id IS 'Khóa chính Idempotency Key (UUID của Domain Event từ RabbitMQ Envelope)';
