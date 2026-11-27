package vn.rikkei.cinemabox.common;

/** Dữ liệu duy nhất bị trùng (ví dụ email khách hàng đã tồn tại). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
