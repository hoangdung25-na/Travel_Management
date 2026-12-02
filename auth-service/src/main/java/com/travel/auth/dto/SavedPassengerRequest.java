package com.travel.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.time.LocalDate;

@Builder
public record SavedPassengerRequest(
        @NotBlank(message = "Họ và tên hành khách không được để trống")
        @Size(max = 100, message = "Họ và tên không vượt quá 100 ký tự")
        String fullName,

        @Size(max = 50, message = "Mối quan hệ không vượt quá 50 ký tự")
        String relationship,

        @Pattern(regexp = "^$|^(ADULT|CHILD|INFANT)$", message = "Loại hành khách phải là ADULT, CHILD hoặc INFANT")
        String passengerType,

        @Pattern(regexp = "^$|^(MALE|FEMALE|OTHER)$", message = "Giới tính phải là MALE, FEMALE hoặc OTHER")
        String gender,

        LocalDate dateOfBirth,

        @Size(max = 30, message = "Số CCCD/Hộ chiếu không vượt quá 30 ký tự")
        String idCardNumber,

        @Size(max = 80, message = "Quốc tịch không vượt quá 80 ký tự")
        String nationality
) {
}
