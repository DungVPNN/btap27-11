# Bài làm CinemaBox – Database + Backend

Họ tên: (điền họ tên)
Mã sinh viên: (điền mã sinh viên)
Lớp: (điền lớp)

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/showtimes/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Đã hoàn thành đủ 3 truy vấn Intern, 3 yêu cầu Fresher và API mẫu showtime/khách hàng. Toàn bộ test chạy xanh bằng `mvn test`.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Tôi khoá dòng suất chiếu bằng `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) trước khi đọc `available_seats`, trong cùng transaction với thao tác trừ ghế và ghi vé. Vì vậy các request đồng thời trên cùng một suất chiếu xếp hàng tuần tự: request sau chỉ đọc số ghế sau khi request trước đã commit, nên không thể hai request cùng thấy đủ ghế rồi cùng trừ. Tôi chọn khoá bi quan thay vì kiểm tra rồi cập nhật thông thường vì cách đó có khe hở tranh chấp (lost update). Đã kiểm chứng bằng test `datVeDongThoi_khongBanVuotSoGhe`: 10 request đồng thời vào suất còn 5 ghế, kết quả đúng 5 request 201, 5 request 409, `available_seats = 0` và tổng vé CONFIRMED = 5.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ thao tác đặt vé nằm trong một phương thức `@Transactional`. Tôi gọi `PaymentGateway.charge(...)` trước khi trừ ghế và lưu vé; nếu cổng thanh toán ném `PaymentFailedException` thì exception thoát ra khỏi service, transaction bị đánh dấu rollback nên không có dòng booking nào được ghi và số ghế giữ nguyên. `GlobalExceptionHandler` bắt `PaymentFailedException` trả 402 `PAYMENT_FAILED`. Đã kiểm chứng bằng test `thanhToanBiTuChoi_thiDuLieuDuocHoanTac` (đặt 10 vé × 200.000 = 2.000.000 đồng, vượt hạn mức 1.000.000): nhận 402, `available_seats` vẫn 20, không có vé CONFIRMED.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Lớp `BookingApiTest` (JUnit 5 + Spring Boot Test + MockMvc):

| Test | Kiểm tra |
|---|---|
| `thanhToanBiTuChoi_thiDuLieuDuocHoanTac` | Thanh toán bị từ chối trả 402 `PAYMENT_FAILED`; số ghế và số vé CONFIRMED không đổi. |
| `datVeDongThoi_khongBanVuotSoGhe` | 10 request đồng thời vào suất còn 5 ghế: đúng 5 vé được bán, 5 request nhận 409, ghế không âm, mọi vé CONFIRMED có `payment_ref`. |
| `datVeDongThoiLanThanhToanLoi_duLieuVanDung` | 8 request đồng thời lẫn 4 request bị thanh toán từ chối: đúng 4 vé thành công, 4 request nhận 402, dữ liệu ghế/vé vẫn khớp. |
| `huyVe_traLaiGhe_vaHuyLanHaiTra409` | Huỷ vé trả lại đúng số ghế, trạng thái chuyển CANCELLED; huỷ lần hai trả 409 `INVALID_STATE`. |

Ngoài ra `TuKiemTraTest` (có sẵn, không sửa) kiểm tra môi trường và API mẫu; chạy `mvn test` được 6/6 test xanh.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Làm sao chống bán vượt ghế khi nhiều request đặt cùng lúc? | AI gợi ý hai cách: khoá bi quan trên dòng showtime, hoặc cập nhật nguyên tử `UPDATE ... WHERE available_seats >= ?`. | Giữ cách khoá bi quan vì code dễ đọc, kiểm tra đủ ghế và trừ ghế nằm trong cùng transaction. Đã kiểm chứng bằng test 10 luồng, 5 ghế: không bán vượt. |
| 2 | Làm sao để lỗi thanh toán không để lại vé hoặc ghế đã trừ? | AI gợi ý đặt toàn bộ xử lý trong `@Transactional`, gọi thanh toán trước khi ghi dữ liệu và để exception runtime kích hoạt rollback. | Giữ, vì đúng yêu cầu hoàn tác. Đã kiểm chứng bằng test 402: ghế giữ nguyên, không có vé CONFIRMED. |
| 3 | Cần bắt những exception nào để JSON hỏng, page/size sai, email trùng không trả 500? | AI liệt kê `MethodArgumentNotValidException`, `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`, `DataIntegrityViolationException`. | Giữ và bổ sung thêm `BadRequestException`, `ConflictException`, `NotEnoughSeatsException`, `InvalidStateException` cho đúng mã lỗi của đề. Đã gọi thử API và chạy test. |
| 4 | Câu F2 làm sao giữ cả phim chưa bán được vé? | AI gợi ý `LEFT JOIN` từ `movies` và dùng `COALESCE(SUM(...), 0)`. | Giữ, nhưng sửa điều kiện `status = 'CONFIRMED'` vào bên trong `CASE WHEN` để không làm mất phim chưa bán vé. Đã chạy thử trên H2: phim `Vũ Điệu Rồng Con` trả `so_ve = 0`, `doanh_thu = 0`. |
