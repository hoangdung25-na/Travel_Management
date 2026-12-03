package com.travel.tour.dto;

import com.travel.tour.constant.TourStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record TourSearchCriteria(
        String keyword,
        String destination,

        @PositiveOrZero(message = "Giá tối thiểu phải lớn hơn hoặc bằng 0")
        BigDecimal minPrice,

        @PositiveOrZero(message = "Giá tối đa phải lớn hơn hoặc bằng 0")
        BigDecimal maxPrice,

        TourStatus status,
        Boolean allStatus,

        @Min(value = 0, message = "Số trang phải lớn hơn hoặc bằng 0")
        Integer page,

        @Min(value = 1, message = "Số bản ghi mỗi trang phải từ 1 đến 100")
        @Max(value = 100, message = "Số bản ghi mỗi trang tối đa là 100")
        Integer size
) {
    public TourSearchCriteria {
        if (page == null) {
            page = 0;
        }
        if (size == null) {
            size = 10;
        }
    }
}
