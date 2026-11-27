package vn.rikkei.cinemabox.showtime;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    /**
     * Khoá dòng suất chiếu theo kiểu ghi (SELECT ... FOR UPDATE). Mọi giao dịch đặt/huỷ vé
     * của cùng một suất chiếu sẽ xếp hàng, nhờ đó không thể đọc cùng một số ghế trống.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Showtime s where s.id = :id")
    Optional<Showtime> findByIdForUpdate(@Param("id") Long id);
}
