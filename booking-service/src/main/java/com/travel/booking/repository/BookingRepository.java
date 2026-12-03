package com.travel.booking.repository;

import com.travel.booking.constant.BookingStatus;
import com.travel.booking.entity.Booking;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    // Tìm danh sách booking của một User có phân trang, sắp xếp mới nhất lên đầu
    Page<Booking> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    // Tìm đơn hàng theo mã công khai hiển thị (bookingCode)
    Optional<Booking> findByBookingCode(String bookingCode);

    // Kiểm tra xem mã bookingCode đã tồn tại chưa
    boolean existsByBookingCode(String bookingCode);

    // FETCH JOIN lấy Booking cùng danh sách Passengers trong 1 câu SELECT duy nhất (Giải quyết vấn đề N+1 Query)
    @Query("SELECT DISTINCT b FROM Booking b LEFT JOIN FETCH b.passengers WHERE b.id = :id")
    Optional<Booking> findByIdWithPassengers(@Param("id") UUID id);

    // Khóa bi quan (Pessimistic Write Lock) cho chuyển trạng thái Saga an toàn đồng thời
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") UUID id);

    // Khóa bi quan kèm hành khách (dùng khi hủy đơn / đếm số ghế hoàn trả)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT DISTINCT b FROM Booking b LEFT JOIN FETCH b.passengers WHERE b.id = :id")
    Optional<Booking> findByIdWithPassengersForUpdate(@Param("id") UUID id);

    // Khóa an toàn đa instance các đơn quá hạn giữ chỗ bằng FOR UPDATE SKIP LOCKED
    @Query(value = "SELECT * FROM bookings " +
            "WHERE status IN ('PENDING', 'PAYMENT_PENDING') " +
            "AND expires_at IS NOT NULL AND expires_at <= NOW() " +
            "ORDER BY expires_at ASC LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<Booking> lockExpiredBookings(@Param("limit") int limit);

    // Tra cứu phân trang cho Admin (có lọc theo từ khóa và trạng thái, dùng batch fetch cho passengers)
    @Query("SELECT b FROM Booking b " +
            "WHERE (:status IS NULL OR b.status = :status) " +
            "AND (:keywordPattern IS NULL " +
            "OR LOWER(b.bookingCode) LIKE :keywordPattern " +
            "OR LOWER(COALESCE(b.tourTitle, '')) LIKE :keywordPattern " +
            "OR LOWER(COALESCE(b.contactName, '')) LIKE :keywordPattern " +
            "OR LOWER(COALESCE(b.contactEmail, '')) LIKE :keywordPattern " +
            "OR LOWER(COALESCE(b.contactPhone, '')) LIKE :keywordPattern)")
    Page<Booking> searchAdminBookings(
            @Param("keywordPattern") String keywordPattern,
            @Param("status") BookingStatus status,
            Pageable pageable);

    // Lấy danh sách đơn hàng đã xác nhận theo lịch khởi hành kèm hành khách (cho phân hệ Guide)
    @Query("SELECT DISTINCT b FROM Booking b LEFT JOIN FETCH b.passengers " +
            "WHERE b.tourScheduleId = :scheduleId AND b.status = com.travel.booking.constant.BookingStatus.CONFIRMED " +
            "ORDER BY b.createdAt ASC")
    List<Booking> findConfirmedByTourScheduleIdWithPassengers(@Param("scheduleId") UUID scheduleId);
}
