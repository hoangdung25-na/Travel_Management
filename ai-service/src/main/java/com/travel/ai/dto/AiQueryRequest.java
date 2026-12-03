package com.travel.ai.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;

/**
 * Request DTO tìm kiếm ngữ nghĩa và tư vấn Tour AI
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiQueryRequest {

    @NotBlank(message = "Nội dung câu hỏi không được để trống")
    @Size(max = 1000, message = "Nội dung câu hỏi tối đa 1000 ký tự")
    @JsonAlias({"promptText", "prompt"})
    private String queryText;

    @PositiveOrZero(message = "Ngân sách tối đa phải lớn hơn hoặc bằng 0")
    private BigDecimal maxBudget;

    @Size(max = 120, message = "Tên điểm đến tối đa 120 ký tự")
    private String destination;

    @Min(value = 1, message = "topK phải từ 1 đến 10")
    @Max(value = 10, message = "topK tối đa là 10")
    @Builder.Default
    private Integer topK = 5;
}
