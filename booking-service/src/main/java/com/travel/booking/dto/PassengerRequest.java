package com.travel.booking.dto;

import com.travel.booking.constant.PassengerType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.time.LocalDate;

@Builder
public record PassengerRequest(
        @NotBlank(message = "Họ và tên hành khách không được để trống")
        @Size(max = 100, message = "Họ và tên hành khách không vượt quá 100 ký tự")
        String fullName,

        @Past(message = "Ngày sinh hành khách phải nhỏ hơn ngày hiện tại")
        LocalDate dateOfBirth,

        @NotNull(message = "Loại vé hành khách không được để trống")
        PassengerType passengerType,

        @Size(max = 30, message = "Số CCCD/Passport không vượt quá 30 ký tự")
        String idCardNumber,

        @Size(max = 10, message = "Giới tính không vượt quá 10 ký tự")
        String gender,

        @Size(max = 80, message = "Quốc tịch không vượt quá 80 ký tự")
        String nationality
) {
    public PassengerRequest(String fullName, LocalDate dateOfBirth, PassengerType passengerType, String idCardNumber) {
        this(fullName, dateOfBirth, passengerType, idCardNumber, null, null);
    }
}
