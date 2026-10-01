-- ==============================================================================
-- FLYWAY MIGRATION: V2__seed_templates.sql
-- DỰ ÁN: LMS Microservices Platform
-- DỊCH VỤ: Notification Service (DES-SRV-06)
-- MỤC ĐÍCH: Nạp danh mục mẫu giao diện Thymeleaf (In-App Text & HTML Email)
-- ==============================================================================

INSERT INTO notification_templates (code, name, channel, subject_template, body_template, description, is_active)
VALUES
-- 1. Auth Service
('USER_REGISTERED_EMAIL', 'Chào mừng thành viên mới', 'EMAIL',
 'Chào mừng bạn đến với Nền tảng LMS - BrainZone!',
 '<p>Xin chào <strong th:text="${fullName}">Học viên</strong>,</p><p>Tài khoản của bạn (<span th:text="${email}">email</span>) đã được khởi tạo thành công trên hệ thống LMS. Chúc bạn có những trải nghiệm học tập tuyệt vời!</p>',
 'Email chào mừng sau khi đăng ký tài khoản thành công', true),

('PASSWORD_RESET_EMAIL', 'Yêu cầu đặt lại mật khẩu', 'EMAIL',
 'Mã OTP / Yêu cầu đặt lại mật khẩu tài khoản LMS',
 '<p>Xin chào <strong th:text="${fullName}">Người dùng</strong>,</p><p>Hệ thống nhận được yêu cầu đặt lại mật khẩu. Mã OTP xác thực của bạn là: <strong style="font-size: 20px; color: #2563eb;" th:text="${otpCode}">123456</strong>.</p><p>Mã này có hiệu lực trong 15 phút. Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email.</p>',
 'Email gửi OTP hoặc liên kết đặt lại mật khẩu', true),

-- 2. Course Service
('COURSE_APPROVED_INAPP', 'Khóa học được phê duyệt', 'IN_APP', NULL,
 'Khóa học "[(${courseTitle})]" của bạn đã được kiểm duyệt và chính thức xuất bản trên hệ thống.',
 'Thông báo In-app cho Giảng viên khi khóa học được Admin phê duyệt', true),

('COURSE_APPROVED_EMAIL', 'Khóa học được phê duyệt xuất bản', 'EMAIL',
 'Khóa học "[(${courseTitle})]" của bạn đã được phê duyệt!',
 '<p>Xin chào Giảng viên <strong th:text="${instructorName}">Thầy/Cô</strong>,</p><p>Khóa học <strong>"[(${courseTitle})]"</strong> của bạn đã vượt qua khâu kiểm duyệt nội dung và được xuất bản công khai trên nền tảng LMS.</p><p>Học viên hiện đã có thể tìm kiếm và ghi danh khóa học.</p>',
 'Email thông báo khóa học được duyệt xuất bản', true),

('COURSE_REJECTED_INAPP', 'Khóa học bị từ chối phê duyệt', 'IN_APP', NULL,
 'Khóa học "[(${courseTitle})]" chưa được duyệt. Lý do: [(${reason})]. Vui lòng chỉnh sửa và gửi lại.',
 'Thông báo In-app cho Giảng viên khi khóa học bị từ chối kiểm duyệt', true),

('COURSE_REJECTED_EMAIL', 'Thông báo từ chối kiểm duyệt khóa học', 'EMAIL',
 'Cần chỉnh sửa nội dung khóa học "[(${courseTitle})]"',
 '<p>Xin chào Giảng viên <strong th:text="${instructorName}">Thầy/Cô</strong>,</p><p>Rất tiếc, khóa học <strong>"[(${courseTitle})]"</strong> chưa thể phê duyệt do: <em>[(${reason})]</em>.</p><p>Vui lòng cập nhật lại nội dung theo góp ý và gửi yêu cầu kiểm duyệt mới.</p>',
 'Email thông báo lý do từ chối khóa học', true),

('COURSE_SUSPENDED_INAPP', 'Khóa học bị tạm ngưng', 'IN_APP', NULL,
 'Khóa học "[(${courseTitle})]" đã bị tạm ngưng xuất bản do vi phạm chính sách: [(${reason})].',
 'Thông báo In-app cho Giảng viên khi khóa học bị đình chỉ', true),

('COURSE_SUSPENDED_EMAIL', 'Cảnh báo tạm ngưng khóa học', 'EMAIL',
 'Cảnh báo: Khóa học "[(${courseTitle})]" bị tạm ngưng xuất bản',
 '<p>Xin chào Giảng viên <strong th:text="${instructorName}">Thầy/Cô</strong>,</p><p>Hệ thống xin thông báo khóa học <strong>"[(${courseTitle})]"</strong> đã bị tạm ngưng do: <em>[(${reason})]</em>.</p><p>Vui lòng liên hệ ban quản trị để được hỗ trợ giải quyết.</p>',
 'Email cảnh báo tạm ngưng khóa học', true),

('COURSE_UPDATED_INAPP', 'Cập nhật nội dung khóa học', 'IN_APP', NULL,
 'Khóa học "[(${courseTitle})]" vừa bổ sung bài học mới: "[(${lessonTitle})]". Khám phá ngay!',
 'Thông báo In-app cho Học viên khi khóa học đang học có cập nhật nội dung', true),

-- 3. Enrollment Service
('ENROLLMENT_CREATED_INAPP', 'Ghi danh khóa học thành công', 'IN_APP', NULL,
 'Chúc mừng bạn đã ghi danh thành công khóa học "[(${courseTitle})]". Hãy bắt đầu học bài đầu tiên!',
 'Thông báo In-app xác nhận ghi danh', true),

('ENROLLMENT_CREATED_EMAIL', 'Xác nhận ghi danh khóa học', 'EMAIL',
 'Xác nhận ghi danh thành công khóa học: [(${courseTitle})]',
 '<p>Xin chào <strong th:text="${studentName}">Học viên</strong>,</p><p>Bạn đã ghi danh thành công khóa học <strong>"[(${courseTitle})]"</strong>.</p><p>Bạn có thể truy cập và bắt đầu học ngay bây giờ tại hệ thống LMS.</p>',
 'Email xác nhận ghi danh / hóa đơn thanh toán', true),

('COURSE_COMPLETED_INAPP', 'Hoàn thành khóa học', 'IN_APP', NULL,
 'Chúc mừng bạn đã hoàn thành 100% tiến độ khóa học "[(${courseTitle})]". Hãy nhận chứng chỉ của bạn!',
 'Thông báo In-app chúc mừng học viên hoàn thành khóa học', true),

('CERTIFICATE_ISSUED_INAPP', 'Cấp chứng chỉ hoàn thành', 'IN_APP', NULL,
 'Chứng chỉ điện tử cho khóa học "[(${courseTitle})]" đã sẵn sàng. Mã chứng chỉ: [(${certificateCode})].',
 'Thông báo In-app kèm link xem chứng chỉ', true),

('CERTIFICATE_ISSUED_EMAIL', 'Cấp chứng chỉ điện tử hoàn thành khóa học', 'EMAIL',
 'Chứng chỉ hoàn thành khóa học [(${courseTitle})] của bạn',
 '<p>Xin chào <strong th:text="${studentName}">Học viên</strong>,</p><p>Chúc mừng bạn đã xuất sắc hoàn thành khóa học <strong>"[(${courseTitle})]"</strong>!</p><p>Chứng chỉ điện tử của bạn có mã định danh: <strong th:text="${certificateCode}">CERT-12345</strong>.</p><p>Bạn có thể xem và tải về chứng chỉ PDF đính kèm hoặc qua liên kết hệ thống.</p>',
 'Email gửi chứng chỉ hoàn thành khóa học', true),

-- 4. Assessment Service
('QUIZ_SUBMITTED_INAPP', 'Kết quả bài kiểm tra', 'IN_APP', NULL,
 'Bạn đã nộp bài quiz "[(${quizTitle})]". Điểm số đạt được: [(${score})]/[(${totalScore})] ([(${resultStatus})]).',
 'Thông báo In-app điểm thi trắc nghiệm', true),

-- 5. Community Service
('QUESTION_CREATED_INAPP', 'Câu hỏi thảo luận mới', 'IN_APP', NULL,
 '[(${authorName})] vừa đặt câu hỏi trong bài giảng "[(${lessonTitle})]": "[(${questionTitle})]".',
 'Thông báo In-app câu hỏi mới trong khóa học', true),

('ANSWER_POSTED_INAPP', 'Phản hồi thảo luận mới', 'IN_APP', NULL,
 '[(${authorName})] vừa trả lời câu hỏi của bạn: "[(${answerSnippet})]".',
 'Thông báo In-app khi có câu trả lời mới', true),

('ANSWER_ACCEPTED_INAPP', 'Câu trả lời được chấp thuận', 'IN_APP', NULL,
 'Câu trả lời của bạn cho câu hỏi "[(${questionTitle})]" đã được chấp nhận là câu trả lời tốt nhất!',
 'Thông báo In-app câu trả lời được vote giải pháp', true),

('REVIEW_POSTED_INAPP', 'Đánh giá khóa học mới', 'IN_APP', NULL,
 'Học viên [(${studentName})] vừa đánh giá [(${rating})] sao cho khóa học "[(${courseTitle})]".',
 'Thông báo In-app cho giảng viên khi nhận review', true),

('ANNOUNCEMENT_POSTED_INAPP', 'Thông báo khóa học', 'IN_APP', NULL,
 'Giảng viên [(${instructorName})] vừa đăng thông báo mới trong khóa học "[(${courseTitle})]": [(${title})].',
 'Thông báo In-app phát sóng toàn khóa học', true),

('ANNOUNCEMENT_POSTED_EMAIL', 'Thông báo từ giảng viên khóa học', 'EMAIL',
 '[LMS] Thông báo từ khóa học [(${courseTitle})]: [(${title})]',
 '<p>Xin chào <strong th:text="${studentName}">Học viên</strong>,</p><p>Giảng viên <strong>[(${instructorName})]</strong> vừa gửi thông báo mới tới toàn thể lớp học <strong>"[(${courseTitle})]"</strong>:</p><div style="padding: 12px; background: #f3f4f6; border-left: 4px solid #3b82f6;"><h3>[(${title})]</h3><p>[(${content})]</p></div>',
 'Email phát sóng thông báo toàn khóa học', true)
ON CONFLICT (code) DO NOTHING;
