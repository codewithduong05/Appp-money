# Changelog

## 2.0

### Sửa lỗi quan trọng
- Máy mới không còn có thể tự ghi đè bản sao lưu trên đám mây.
- Số dư ví luôn khớp với giao dịch, kể cả khi xóa ví có chuyển khoản.
- Sao lưu bị gián đoạn không làm hỏng bản cũ; khôi phục được kiểm tra và xem trước trước khi áp dụng.
- Lỗi đăng nhập Google được giải thích thay vì im lặng.
- Ngày và tháng luôn theo giờ Việt Nam.

### Mới
- Đồng bộ nhiều thiết bị, có danh sách xung đột để lấy lại bản bị thay.
- Giao dịch: chi tiết, nhân bản, lưu mẫu, lọc theo ví, chuyển ví và khoảng ngày, tìm theo số tiền, nút số tiền tùy chỉnh.
- Giao dịch định kỳ và mục tiêu tiết kiệm.
- Ngân sách: sao chép từ tháng trước, lịch sử, ngưỡng cảnh báo tới 100%.
- Báo cáo theo ngày, tuần, tháng, năm hoặc tùy chọn; so sánh kỳ trước và cùng kỳ năm trước; dòng tiền 6 và 12 tháng; phân bổ ví.
- Tổng quan: phân tích tháng, chọn và sắp xếp các mục.
- Xuất/nhập JSON, xuất CSV, bản dự phòng trên máy trước mỗi lần thay dữ liệu.

### Thay đổi
- Cài mới bắt đầu với một ví trống. Dữ liệu mẫu chỉ được nạp khi chọn trong Cài đặt.
- Ứng dụng không tự đăng nhập. Tự động sao lưu chạy mỗi ngày một lần, sau khi bạn đã tự sao lưu lần đầu.
- Cơ sở dữ liệu nâng lên phiên bản 3; dữ liệu cũ được giữ nguyên.
