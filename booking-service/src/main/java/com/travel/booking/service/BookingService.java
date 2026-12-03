package com.travel.booking.service;

import com.travel.booking.dto.CancelBookingRequest;
import com.travel.booking.dto.CheckInPassengerRequest;
import com.travel.booking.dto.CreateBookingRequest;
import com.travel.booking.viewmodel.BookingDetailVm;
import com.travel.booking.viewmodel.BookingStatusHistoryVm;
import com.travel.booking.viewmodel.BookingVm;
import com.travel.booking.viewmodel.GuidePassengerVm;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface BookingService {

    // Khởi tạo đơn đặt tour mới và lưu Outbox Event (Saga Initiator)
    BookingVm createBooking(UUID userId, CreateBookingRequest request);

    // Lấy danh sách booking của User có phân trang
    Page<BookingVm> getMyBookings(UUID userId, Pageable pageable);

    // Lấy chi tiết đơn đặt tour (bao gồm thông tin liên hệ, hành khách và lịch sử trạng thái)
    BookingDetailVm getBookingDetail(UUID userId, UUID bookingId);

    // Lấy riêng chuỗi lịch sử kiểm toán trạng thái đơn hàng
    List<BookingStatusHistoryVm> getBookingHistory(UUID userId, UUID bookingId);

    // Yêu cầu hủy đơn đặt tour (Khách hàng hoặc Admin hoàn tiền)
    BookingVm cancelBooking(UUID userId, UUID bookingId, CancelBookingRequest request);

    // Lấy danh sách đơn đặt tour phân trang cho Admin (kèm batch-loaded statusHistory)
    Page<BookingDetailVm> getAllBookings(String keyword, com.travel.booking.constant.BookingStatus status, Pageable pageable);

    // Lấy danh sách hành khách của 1 lịch khởi hành cho Hướng dẫn viên được phân công (hoặc Admin)
    List<GuidePassengerVm> getGuideScheduleManifest(UUID userId, UUID scheduleId);

    // Điểm danh hành khách (chỉ Guide được phân công lịch đó hoặc Admin)
    GuidePassengerVm checkInPassenger(UUID userId, CheckInPassengerRequest request);
}
