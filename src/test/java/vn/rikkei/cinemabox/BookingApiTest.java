package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Test
    void thanhToanBiTuChoi_thiDuLieuDuocHoanTac() throws Exception {
        Showtime showtime = createShowtime(20, 200_000L);
        Customer customer = createCustomer();

        // 200.000 x 10 = 2.000.000 > hạn mức 1.000.000 nên FakePaymentGateway từ chối.
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(customer.getId(), showtime.getId(), 10)))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(20, after.getAvailableSeats(), "Số ghế phải được giữ nguyên khi thanh toán lỗi");
        assertEquals(0, bookingRepository.countByShowtimeIdAndStatus(showtime.getId(), "CONFIRMED"),
                "Không được còn vé CONFIRMED của lần đặt bị thanh toán lỗi");
    }

    @Test
    void datVeDongThoi_khongBanVuotSoGhe() throws Exception {
        Showtime showtime = createShowtime(5, 100_000L);
        Customer customer = createCustomer();

        int soRequest = 10;
        List<Integer> statuses = runConcurrently(soRequest,
                () -> postBooking(customer.getId(), showtime.getId(), 1));

        long created = statuses.stream().filter(s -> s == 201).count();
        long rejected = statuses.stream().filter(s -> s == 409).count();

        assertEquals(5, created, "Chỉ đúng 5 request được đặt khi còn 5 ghế");
        assertEquals(5, rejected, "Các request còn lại phải bị từ chối bằng 409");
        assertTrue(statuses.stream().allMatch(s -> s == 201 || s == 409));

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(0, after.getAvailableSeats());
        assertEquals(5, bookingRepository.countByShowtimeIdAndStatus(showtime.getId(), "CONFIRMED"));
        assertEquals(0, bookingRepository.countConfirmedWithoutPaymentRef(showtime.getId()),
                "Mọi vé CONFIRMED đều phải có payment_ref");

        int soldSeats = bookingRepository.findByShowtimeIdAndStatus(showtime.getId(), "CONFIRMED")
                .stream().mapToInt(Booking::getQuantity).sum();
        assertEquals(5, soldSeats);
        assertEquals(after.getAvailableSeats() + soldSeats, 5);
    }

    @Test
    void datVeDongThoiLanThanhToanLoi_duLieuVanDung() throws Exception {
        Showtime showtime = createShowtime(10, 200_000L);
        Customer customer = createCustomer();

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tasks.add(() -> postBooking(customer.getId(), showtime.getId(), 1));
        }
        for (int i = 0; i < 4; i++) {
            // 200.000 x 6 = 1.200.000 > 1.000.000: thanh toán bị từ chối.
            tasks.add(() -> postBooking(customer.getId(), showtime.getId(), 6));
        }

        List<Integer> statuses = runConcurrently(tasks);
        long created = statuses.stream().filter(s -> s == 201).count();
        long paymentFailed = statuses.stream().filter(s -> s == 402).count();

        assertEquals(4, created);
        assertEquals(4, paymentFailed);

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        long confirmed = bookingRepository.countByShowtimeIdAndStatus(showtime.getId(), "CONFIRMED");
        assertEquals(4, confirmed);
        assertEquals(6, after.getAvailableSeats());
        assertEquals(0, bookingRepository.countConfirmedWithoutPaymentRef(showtime.getId()));
        assertEquals(10, after.getAvailableSeats() + confirmed);
    }

    @Test
    void huyVe_traLaiGhe_vaHuyLanHaiTra409() throws Exception {
        Showtime showtime = createShowtime(10, 100_000L);
        Customer customer = createCustomer();

        String bookingJson = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(customer.getId(), showtime.getId(), 2)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode booking = objectMapper.readTree(bookingJson);
        long bookingId = booking.get("id").asLong();
        assertEquals(8, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(10, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats(),
                "Huỷ vé phải trả lại đúng số ghế");

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
    }

    private int postBooking(Long customerId, Long showtimeId, int quantity) throws Exception {
        return mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, quantity)))
                .andReturn().getResponse().getStatus();
    }

    private List<Integer> runConcurrently(int count, Callable<Integer> task) throws Exception {
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            tasks.add(task);
        }
        return runConcurrently(tasks);
    }

    private List<Integer> runConcurrently(List<Callable<Integer>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();

            List<Integer> results = new ArrayList<>();
            for (Future<Integer> future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private Customer createCustomer() {
        Customer customer = new Customer();
        customer.setFullName("Khách Test");
        customer.setEmail("test-" + UUID.randomUUID() + "@example.com");
        customer.setPhone("0900000000");
        customer.setMemberLevel("STANDARD");
        customer.setCreatedAt(LocalDateTime.now().withNano(0));
        return customerRepository.saveAndFlush(customer);
    }

    private Showtime createShowtime(int seats, long price) {
        Showtime showtime = new Showtime();
        showtime.setMovie(movieRepository.findById(1L).orElseThrow());
        showtime.setRoom(roomRepository.findById(1L).orElseThrow());
        showtime.setStartTime(LocalDateTime.now().plusDays(1).withNano(0));
        showtime.setPrice(price);
        showtime.setAvailableSeats(seats);
        return showtimeRepository.saveAndFlush(showtime);
    }

    private String body(Long customerId, Long showtimeId, int quantity) {
        return "{\"customerId\":" + customerId
                + ",\"showtimeId\":" + showtimeId
                + ",\"quantity\":" + quantity + "}";
    }
}
