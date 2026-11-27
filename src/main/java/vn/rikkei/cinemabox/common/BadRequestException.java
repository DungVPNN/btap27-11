package vn.rikkei.cinemabox.common;

/** Tham số hoặc yêu cầu không hợp lệ nhưng không thuộc lỗi kiểm tra dữ liệu của body. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
