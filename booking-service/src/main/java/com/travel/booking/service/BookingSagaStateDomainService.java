package com.travel.booking.service;

import com.travel.booking.constant.BookingStatus;
import com.travel.booking.entity.Booking;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import org.springframework.stereotype.Service;

@Service
public class BookingSagaStateDomainService {

    /**
     * Chuyển trạng thái khi Tour Service xác nhận giữ chỗ thành công: PENDING -> PAYMENT_PENDING
     */
    public void validateAndTransitionToSeatsReserved(Booking booking) {
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Không thể chuyển sang trạng thái chờ thanh toán vì đơn hàng ở trạng thái: " + booking.getStatus());
        }
        booking.setStatus(BookingStatus.PAYMENT_PENDING);
    }

    /**
     * Chuyển trạng thái khi Payment Service xác nhận thanh toán thành công: chỉ chấp nhận PAYMENT_PENDING -> CONFIRMED
     */
    public void validateAndTransitionToConfirmed(Booking booking) {
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            return; // Idempotent: Đã xác nhận trước đó thì không báo lỗi
        }
        if (booking.getStatus() != BookingStatus.PAYMENT_PENDING) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Chỉ có thể xác nhận đơn hàng đang ở trạng thái PAYMENT_PENDING (hiện tại: " + booking.getStatus() + ")");
        }
        booking.setStatus(BookingStatus.CONFIRMED);
    }

    /**
     * Chuyển trạng thái sang CANCELLED (khi giữ chỗ thất bại / thanh toán thất bại / quá hạn / người dùng yêu cầu hủy)
     */
    public void validateAndTransitionToCancelled(Booking booking) {
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Không thể hủy đơn hàng đã hoàn tất thanh toán thành công qua API này");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return; // Idempotent: Đã hủy trước đó thì giữ nguyên
        }
        booking.setStatus(BookingStatus.CANCELLED);
    }

    /**
     * Chuyển trạng thái sang CANCELLED bởi Quản trị viên (hỗ trợ hoàn tiền & hủy đơn CONFIRMED)
     */
    public void validateAndTransitionToCancelledByAdmin(Booking booking) {
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return; // Idempotent
        }
        booking.setStatus(BookingStatus.CANCELLED);
    }
}
