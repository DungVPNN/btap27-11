package vn.rikkei.cinemabox.common;

/** Suất chiếu không còn đủ ghế trống. */
public class NotEnoughSeatsException extends RuntimeException {

    public NotEnoughSeatsException(String message) {
        super(message);
    }
}
