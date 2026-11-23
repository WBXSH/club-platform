package com.g01.club.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ClubSaveDTO {

    @NotBlank(message = "社团名称不能为空")
    @Size(max = 50, message = "社团名称长度不能超过 50")
    private String name;

    @NotBlank(message = "社团类别不能为空")
    @Size(max = 20)
    private String category;

    private Long leaderUserId;

    private Long advisorUserId;

    @NotNull(message = "年度预算不能为空")
    @DecimalMin(value = "0.00", message = "年度预算不能为负数")
    private BigDecimal budgetTotal;

    @Size(max = 500, message = "简介长度不能超过 500")
    private String description;

    private Integer status;
}
