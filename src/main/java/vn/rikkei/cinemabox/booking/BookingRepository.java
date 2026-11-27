package vn.rikkei.cinemabox.booking;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    /** Khoá dòng vé khi huỷ để hai request huỷ cùng lúc không trả ghế hai lần. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Query("select count(b) from Booking b where b.showtime.id = :showtimeId and b.status = :status")
    long countByShowtimeIdAndStatus(@Param("showtimeId") Long showtimeId, @Param("status") String status);

    @Query("""
            select count(b) from Booking b
            where b.showtime.id = :showtimeId
              and b.status = 'CONFIRMED'
              and (b.paymentRef is null or b.paymentRef = '')
            """)
    long countConfirmedWithoutPaymentRef(@Param("showtimeId") Long showtimeId);

    @Query("select b from Booking b where b.showtime.id = :showtimeId and b.status = :status")
    List<Booking> findByShowtimeIdAndStatus(@Param("showtimeId") Long showtimeId, @Param("status") String status);
}
