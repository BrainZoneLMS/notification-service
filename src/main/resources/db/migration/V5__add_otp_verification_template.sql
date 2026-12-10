-- ==============================================================================
-- FLYWAY MIGRATION: V5__add_otp_verification_template.sql
-- DỊCH VỤ: Notification Service (DES-SRV-06)
-- MỤC ĐÍCH: Bổ sung mẫu email xác thực OTP cho sự kiện OTP_SENT (REGISTER / LOGIN_MFA)
-- ==============================================================================

INSERT INTO notification_templates (code, name, channel, subject_template, body_template, description, is_active)
VALUES (
    'OTP_VERIFICATION_EMAIL',
    'Mã xác thực OTP tài khoản',
    'EMAIL',
    '[(${otpSubject != null ? otpSubject : ''Mã xác thực OTP tài khoản BrainZone LMS''})]',
    '<p>Xin chào <strong th:text="${fullName}">Người dùng</strong>,</p><p th:text="${otpDescription}">Mã OTP xác thực của bạn là:</p><p><strong style="font-size: 20px; color: #2563eb;" th:text="${otpCode}">123456</strong></p><p>Mã này có hiệu lực trong <span th:text="${expiresInMinutes != null ? expiresInMinutes : 15}">15</span> phút.</p>',
    'Email gửi mã OTP xác thực đăng ký hoặc đăng nhập hai lớp (OTP_SENT)',
    true
)
ON CONFLICT (code) DO NOTHING;
